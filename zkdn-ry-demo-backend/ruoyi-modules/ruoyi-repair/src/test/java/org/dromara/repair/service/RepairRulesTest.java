package org.dromara.repair.service;

import org.dromara.repair.domain.RepairApi.Form;
import org.dromara.repair.domain.RepairException;
import org.dromara.repair.domain.RepairRows.Event;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RepairRulesTest {

    @Test
    void draftAcceptsPartialFormAndOrderRequiresPhoneDigits() {
        Form form = new Form();
        form.setContactPhone("  010  ");
        var fields = RepairInput.fields(form, false);
        assertEquals("010", fields.getContactPhone());
        assertDoesNotThrow(() -> RepairInput.nonEmptyDraft(fields, false));
        assertEquals(40001, assertThrows(RepairException.class, () -> RepairInput.fields(form, true)).code());

        Form order = orderForm();
        order.setContactPhone("+86 (010) 0000-0000");
        assertEquals("+86 (010) 0000-0000", RepairInput.fields(order, true).getContactPhone());
        order.setContactPhone("123-45");
        assertEquals(40001, assertThrows(RepairException.class, () -> RepairInput.fields(order, true)).code());
        order.setContactPhone(" ".repeat(24) + "0000000");
        assertEquals(40001, assertThrows(RepairException.class, () -> RepairInput.fields(order, true)).code());
    }

    @Test
    void photoUsesActualFormatAndRejectsInvalidUploads() throws IOException {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", output);
        var png = new MockMultipartFile("photo", "C:\\fakepath\\现场照片.jpg", "image/jpeg", output.toByteArray());
        var photo = RepairInput.upload("REPLACE", List.of(png)).photo();
        assertEquals("image/png", photo.getContentType());
        assertEquals("现场照片.jpg", photo.getOriginalFilename());
        assertEquals(400, assertThrows(RepairException.class, () -> RepairInput.upload("KEEP", List.of(png))).code());
        assertEquals(400, assertThrows(RepairException.class, () -> RepairInput.upload("REPLACE", List.of(png, png))).code());

        var fake = new MockMultipartFile("photo", "photo.png", "image/png", new byte[]{1, 2, 3});
        assertEquals(415, assertThrows(RepairException.class, () -> RepairInput.upload("REPLACE", List.of(fake))).code());
        var large = new MockMultipartFile("photo", new byte[RepairInput.MAX_PHOTO_BYTES + 1]);
        assertEquals(413, assertThrows(RepairException.class, () -> RepairInput.upload("REPLACE", List.of(large))).code());
    }

    @Test
    void directSubmissionFingerprintNormalizesSpacesAndDistinguishesFields() {
        Form form = orderForm();
        String first = RepairInput.hash(RepairInput.fields(form, true), null);
        form.setDeviceLocation("  进纸口  ");
        assertEquals(first, RepairInput.hash(RepairInput.fields(form, true), null));
        form.setDeviceLocation("出纸口");
        form.setFaultDescription("打印机出纸时卡纸");
        assertNotEquals(first, RepairInput.hash(RepairInput.fields(form, true), null));
    }

    @Test
    void timelineRejectsMissingOrInconsistentEventsAndSupportsBothTerminalStatuses() {
        Event submit = event(1, "SUBMIT", null, "PENDING");
        Event accept = event(2, "ACCEPT", "PENDING", "REPAIRING");
        Event complete = event(3, "COMPLETE", "REPAIRING", "COMPLETED");
        assertTrue(RepairService.validTimeline("PENDING", List.of(submit)));
        assertTrue(RepairService.validTimeline("REPAIRING", List.of(submit, accept)));
        assertTrue(RepairService.validTimeline("COMPLETED", List.of(submit, accept, complete)));
        assertTrue(RepairService.validTimeline("UNREPAIRABLE", List.of(submit, accept,
            event(3, "MARK_UNREPAIRABLE", "REPAIRING", "UNREPAIRABLE"))));
        assertFalse(RepairService.validTimeline("COMPLETED", List.of(submit, complete)));
        assertFalse(RepairService.validTimeline("UNREPAIRABLE", List.of(submit, accept, complete)));
    }

    @Test
    void shanghaiMidnightSelectsTheNextBusinessDayInUtc() {
        var before = RepairService.BusinessDay.at(Instant.parse("2026-12-06T15:59:59.999Z"));
        var midnight = RepairService.BusinessDay.at(Instant.parse("2026-12-06T16:00:00Z"));
        assertEquals("2026-12-06", before.date().toString());
        assertEquals("2026-12-07", midnight.date().toString());
        assertEquals(before.end(), midnight.start());
        assertEquals(LocalDateTime.parse("2026-12-06T16:00:00"), midnight.start());
        assertEquals(LocalDateTime.parse("2026-12-07T16:00:00"), midnight.end());
    }

    @Test
    void orderFiltersUseShanghaiDatesAndKeepNameAsLiteralText() {
        var filter = RepairInput.orderFilter(42L, "COMPUTER", "COMPLETED", " 甲_乙% ",
            "2026-12-07", "2026-12-07", "asc");
        assertEquals(42L, filter.owner());
        assertEquals("COMPUTER", filter.deviceType());
        assertEquals("COMPLETED", filter.status());
        assertEquals("甲_乙%", filter.reporterName());
        assertEquals(LocalDateTime.parse("2026-12-06T16:00:00"), filter.fromInclusive());
        assertEquals(LocalDateTime.parse("2026-12-07T16:00:00"), filter.toExclusive());
        assertTrue(filter.ascending());
        assertFalse(RepairInput.orderFilter(null, null, null, null, null, null, null).ascending());
    }

    @Test
    void orderFiltersRejectInvalidDatesAndSortDirection() {
        assertEquals(400, assertThrows(RepairException.class,
            () -> RepairInput.orderFilter(null, null, null, null, "2026-02-30", "2026-03-01", null)).code());
        assertEquals(400, assertThrows(RepairException.class,
            () -> RepairInput.orderFilter(null, null, null, null, "2026-12-08", "2026-12-07", null)).code());
        assertEquals(400, assertThrows(RepairException.class,
            () -> RepairInput.orderFilter(null, null, null, null, "2026-12-07", null, null)).code());
        assertEquals(400, assertThrows(RepairException.class,
            () -> RepairInput.orderFilter(null, null, null, null, null, null, "newest")).code());
    }

    private static Form orderForm() {
        Form form = new Form();
        form.setDeviceType("PRINTER");
        form.setDeviceLocation("进纸口");
        form.setFaultDescription("打印机卡纸");
        form.setContactPhone("010-00000000");
        return form;
    }

    private static Event event(int sequence, String action, String from, String to) {
        Event event = new Event();
        event.setEventNo(sequence);
        event.setAction(action);
        event.setFromStatus(from);
        event.setToStatus(to);
        event.setActorName("验收用户");
        event.setOccurredAt(LocalDateTime.parse("2026-12-07T01:00:00"));
        return event;
    }
}
