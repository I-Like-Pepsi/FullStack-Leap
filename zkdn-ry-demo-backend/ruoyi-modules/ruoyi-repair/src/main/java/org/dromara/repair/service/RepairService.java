package org.dromara.repair.service;

import cn.dev33.satoken.stp.StpUtil;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.mybatis.utils.IdGeneratorUtil;
import org.dromara.repair.domain.RepairApi.*;
import org.dromara.repair.domain.RepairException;
import org.dromara.repair.domain.RepairRows.*;
import org.dromara.repair.mapper.RepairMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.dromara.repair.domain.RepairApi.Action.*;
import static org.dromara.repair.domain.RepairApi.Status.*;
import static org.dromara.repair.service.RepairInput.BUSINESS_ZONE;

@Slf4j
@Service
public class RepairService {

    private static final String ACTIVE = "ACTIVE";
    private static final String SUBMITTED = "SUBMITTED";
    private static final String DELETED = "DELETED";

    private final RepairMapper mapper;
    private final TransactionTemplate write;

    public RepairService(RepairMapper mapper, PlatformTransactionManager transactions) {
        this.mapper = mapper;
        this.write = new TransactionTemplate(transactions);
    }

    public DraftSaveResult createDraft(String key, Form form, List<MultipartFile> files) {
        RepairActor actor = RepairActor.reporter();
        String requestKey = RepairInput.key(key);
        FormFields fields = RepairInput.fields(form, false);
        var upload = RepairInput.upload(form.getPhotoAction(), files);
        RepairInput.nonEmptyDraft(fields, upload.photo() != null);
        Draft existing = mapper.draftByKey(actor.id(), requestKey);
        if (existing != null) {
            requireActive(existing);
            return draftSaved(existing);
        }
        try {
            return write.execute(transaction -> {
                Draft draft = new Draft();
                RepairInput.copy(fields, draft);
                draft.setId(IdGeneratorUtil.nextLongId());
                draft.setReporterId(actor.id());
                draft.setDraftKey(requestKey);
                draft.setVersion(1);
                draft.setCreatedAt(now());
                draft.setSavedAt(draft.getCreatedAt());
                mapper.insertDraft(draft);
                storePhoto(draft.getId(), null, upload.photo(), draft.getSavedAt());
                return draftSaved(draft);
            });
        } catch (DuplicateKeyException e) {
            // 唯一键竞争结束后用新的读操作取得已提交的结果。
            Draft winner = mapper.draftByKey(actor.id(), requestKey);
            if (winner == null) {
                throw e;
            }
            requireActive(winner);
            return draftSaved(winner);
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<DraftSummary> drafts(String pageNum, String pageSize) {
        long owner = RepairActor.reporter().id();
        var page = RepairInput.page(pageNum, pageSize);
        var rows = mapper.drafts(owner, page.offset(), page.limit()).stream()
            .map(draft -> new DraftSummary(Long.toString(draft.getId()), draft.getVersion(), draft.getDeviceType(),
                draft.getDeviceLocation(), draft.getFaultDescription(), instant(draft.getSavedAt())))
            .toList();
        return new PageResult<>(rows, mapper.countDrafts(owner));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DraftDetail draftDetail(String draftId) {
        Draft draft = activeDraft(draftId);
        return new DraftDetail(Long.toString(draft.getId()), draft.getVersion(), instant(draft.getSavedAt()), draft.getDeviceType(),
            draft.getDeviceLocation(), draft.getFaultDescription(), draft.getContactPhone(),
            photoInfo(mapper.photo(draft.getId(), null, false)));
    }

    @Transactional
    public DraftSaveResult updateDraft(String draftId, Form form, List<MultipartFile> files) {
        long owner = RepairActor.reporter().id();
        long id = RepairInput.id(draftId);
        int version = RepairInput.version(form.getVersion());
        FormFields fields = RepairInput.fields(form, false);
        var upload = RepairInput.upload(form.getPhotoAction(), files);
        Draft draft = ownedDraft(id, owner, true);
        requireActive(draft);
        checkVersion(draft, version);
        boolean hasPhoto = switch (upload.action()) {
            case KEEP -> mapper.photo(id, null, false) != null;
            case REPLACE -> true;
            case REMOVE -> false;
        };
        RepairInput.nonEmptyDraft(fields, hasPhoto);
        RepairInput.copy(fields, draft);
        draft.setSavedAt(now());
        draft.setVersion(draft.getVersion() + 1);
        mapper.updateDraft(draft);
        if (upload.action() != PhotoAction.KEEP) {
            mapper.removeDraftPhoto(id);
            storePhoto(id, null, upload.photo(), draft.getSavedAt());
        }
        return draftSaved(draft);
    }

    @Transactional
    public void deleteDraft(String draftId, String version) {
        long owner = RepairActor.reporter().id();
        int expected = RepairInput.version(version);
        Draft draft = ownedDraft(RepairInput.id(draftId), owner, true);
        if (DELETED.equals(draft.getState())) {
            return;
        }
        requireActive(draft);
        checkVersion(draft, expected);
        mapper.removeDraftPhoto(draft.getId());
        mapper.finalizeDraft(draft.getId(), DELETED, now());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Photo draftPhoto(String draftId, String version) {
        Draft draft = activeDraft(draftId);
        checkVersion(draft, RepairInput.version(version));
        return requirePhoto(mapper.photo(draft.getId(), null, true));
    }

    public OrderSubmitResult submit(String key, Form form, List<MultipartFile> files) {
        RepairActor actor = RepairActor.reporter();
        if (form.getDraftId() != null || form.getDraftVersion() != null) {
            StpUtil.checkPermission("repair:draft:manage");
            if (key != null) {
                throw RepairInput.invalid("草稿提交使用草稿 ID 和版本");
            }
            long draftId = RepairInput.id(form.getDraftId());
            int expected = RepairInput.version(form.getDraftVersion());
            return write.execute(transaction -> submitDraft(actor, draftId, expected, form, files));
        }

        String requestKey = RepairInput.key(key);
        FormFields fields = RepairInput.fields(form, true);
        var upload = RepairInput.upload(form.getPhotoAction(), files);
        String requestHash = RepairInput.hash(fields, upload.photo());
        Order existing = mapper.orderByKey(actor.id(), requestKey);
        if (existing != null) {
            return directDuplicate(existing, requestHash);
        }
        try {
            return write.execute(transaction -> {
                Order order = insertOrder(actor, fields, null, requestKey, requestHash);
                storePhoto(null, order.getId(), upload.photo(), order.getSubmittedAt());
                return submitted(order, false);
            });
        } catch (DuplicateKeyException e) {
            Order winner = mapper.orderByKey(actor.id(), requestKey);
            if (winner == null) {
                throw e;
            }
            return directDuplicate(winner, requestHash);
        }
    }

    private OrderSubmitResult submitDraft(RepairActor actor, long draftId, int expected, Form form, List<MultipartFile> files) {
        Draft draft = ownedDraft(draftId, actor.id(), true);
        if (SUBMITTED.equals(draft.getState())) {
            Order existing = mapper.orderByDraft(draftId);
            if (existing == null) {
                throw new IllegalStateException("已提交的草稿缺少来源工单");
            }
            return submitted(existing, true);
        }
        requireActive(draft);
        checkVersion(draft, expected);
        FormFields fields = RepairInput.fields(form, true);
        var upload = RepairInput.upload(form.getPhotoAction(), files);
        Order order = insertOrder(actor, fields, draftId, null, null);
        if (upload.action() == PhotoAction.KEEP) {
            mapper.transferDraftPhoto(draftId, order.getId());
        } else {
            mapper.removeDraftPhoto(draftId);
            storePhoto(null, order.getId(), upload.photo(), order.getSubmittedAt());
        }
        mapper.finalizeDraft(draftId, SUBMITTED, order.getSubmittedAt());
        return submitted(order, false);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<MineOrderRow> mine(String pageNum, String pageSize, String deviceType, String status,
                                        String submittedFrom, String submittedTo, String sort) {
        long owner = RepairActor.reporter().id();
        var page = RepairInput.page(pageNum, pageSize);
        var filter = RepairInput.orderFilter(owner, deviceType, status, null, submittedFrom, submittedTo, sort);
        var rows = mapper.orders(filter, page.offset(), page.limit()).stream()
            .map(order -> new MineOrderRow(order.getOrderNo(), order.getDeviceType(),
                instant(order.getSubmittedAt()), order.getStatus()))
            .toList();
        return new PageResult<>(rows, mapper.countOrders(filter));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<OperatorOrderRow> orders(String pageNum, String pageSize, String status, String reporterName,
                                              String submittedFrom, String submittedTo, String sort) {
        RepairActor.operations();
        var page = RepairInput.page(pageNum, pageSize);
        var filter = RepairInput.orderFilter(null, null, status, reporterName, submittedFrom, submittedTo, sort);
        var rows = mapper.orders(filter, page.offset(), page.limit()).stream()
            .map(order -> new OperatorOrderRow(order.getOrderNo(), order.getDeviceType(),
                instant(order.getSubmittedAt()), order.getStatus(), order.getDeviceLocation(), order.getReporterName()))
            .toList();
        return new PageResult<>(rows, mapper.countOrders(filter));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OrderDetail detail(String number) {
        RepairActor actor = RepairActor.current();
        Order order = visibleOrder(RepairInput.orderNo(number), actor.ownerFilter());
        PhotoInfo photo = photoInfo(mapper.photo(null, order.getId(), false));
        List<Event> events = mapper.events(order.getId());
        boolean available = validTimeline(order.getStatus(), events);
        if (!available) {
            log.warn("报修工单时间轴不完整，工单号={}", number);
        }
        List<TimelineEvent> timeline = available ? events.stream()
            .map(event -> new TimelineEvent(event.getEventNo(), event.getAction(), event.getFromStatus(), event.getToStatus(),
                event.getActorName(), instant(event.getOccurredAt())))
            .toList() : List.of();
        return new OrderDetail(number, order.getDeviceType(), instant(order.getSubmittedAt()), order.getStatus(),
            order.getDeviceLocation(), order.getReporterName(), order.getFaultDescription(), order.getContactPhone(),
            photo, order.getAssigneeName(), order.getRepairResult(), order.getRepairNote(), order.getUnrepairableReason(),
            allowedActions(order, actor), available, timeline);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Photo orderPhoto(String number) {
        RepairActor actor = RepairActor.current();
        Order order = visibleOrder(RepairInput.orderNo(number), actor.ownerFilter());
        return requirePhoto(mapper.photo(null, order.getId(), true));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderActionResult accept(String input) {
        RepairActor actor = RepairActor.operations();
        String number = RepairInput.orderNo(input);
        LocalDateTime time = now();
        int changed = mapper.accept(number, actor.id(), actor.name(), time);
        Order order = visibleOrder(number, null);
        if (changed != 1) {
            throw stateConflict(order, 40901, "工单已被接单");
        }
        event(order.getId(), 2, actor, ACCEPT, PENDING, REPAIRING, order.getUpdatedAt());
        return actionResult(number, REPAIRING, order.getUpdatedAt());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderActionResult complete(String number, Completion input) {
        RepairActor actor = RepairActor.operations();
        Map<String, String> errors = new LinkedHashMap<>();
        String result = RepairInput.field(errors, "repairResult", "维修结果", input.repairResult(), 500, true);
        String note = RepairInput.field(errors, "repairNote", "备注", input.repairNote(), 300, true);
        RepairInput.checkFields(errors);
        return close(RepairInput.orderNo(number), actor, COMPLETED, COMPLETE, result, note, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderActionResult unrepairable(String number, Unrepairable input) {
        RepairActor actor = RepairActor.operations();
        Map<String, String> errors = new LinkedHashMap<>();
        String reason = RepairInput.field(errors, "unrepairableReason", "无法修复原因", input.unrepairableReason(), 500, true);
        RepairInput.checkFields(errors);
        return close(RepairInput.orderNo(number), actor, UNREPAIRABLE, MARK_UNREPAIRABLE, null, null, reason);
    }

    private OrderActionResult close(String number, RepairActor actor, Status status, Action action,
                                    String result, String note, String reason) {
        LocalDateTime time = now();
        int changed = mapper.close(number, actor.id(), status.name(), result, note, reason, time);
        Order order = visibleOrder(number, null);
        if (changed != 1) {
            if (REPAIRING.name().equals(order.getStatus()) && !Objects.equals(order.getAssigneeId(), actor.id())) {
                throw RepairActor.forbidden();
            }
            throw stateConflict(order, 40902, "当前状态不支持此操作");
        }
        event(order.getId(), 3, actor, action, REPAIRING, status, order.getUpdatedAt());
        return actionResult(number, status, order.getUpdatedAt());
    }

    public Overview overview() {
        RepairActor.operations();
        BusinessDay day = BusinessDay.at(Instant.now());
        Counts counts = mapper.overview(day.start(), day.end());
        return new Overview(day.date().toString(), BUSINESS_ZONE.getId(), counts.getTodayNew(), counts.getPending(),
            counts.getRepairing(), counts.getCompleted(), counts.getUnrepairable());
    }

    private Draft activeDraft(String draftId) {
        Draft draft = ownedDraft(RepairInput.id(draftId), RepairActor.reporter().id(), false);
        if (!ACTIVE.equals(draft.getState())) {
            throw new RepairException(404, "草稿不可查看");
        }
        return draft;
    }

    private Draft ownedDraft(long id, long owner, boolean lock) {
        Draft draft = mapper.draft(id, owner, lock);
        if (draft == null) {
            throw new RepairException(404, "草稿不可查看");
        }
        return draft;
    }

    private Order visibleOrder(String number, Long owner) {
        Order order = mapper.order(number, owner);
        if (order == null) {
            throw new RepairException(404, "工单不可查看");
        }
        return order;
    }

    private static void requireActive(Draft draft) {
        if (!ACTIVE.equals(draft.getState())) {
            throw new RepairException(40904, "草稿已移出列表");
        }
    }

    private static void checkVersion(Draft draft, int expected) {
        if (draft.getVersion() != expected) {
            throw new RepairException(40903, "草稿已在其他设备更新");
        }
    }

    private Order insertOrder(RepairActor actor, FormFields fields, Long draftId, String key, String hash) {
        Order order = new Order();
        RepairInput.copy(fields, order);
        order.setId(IdGeneratorUtil.nextLongId());
        order.setOrderNo("BX-" + order.getId());
        order.setReporterId(actor.id());
        order.setReporterName(actor.name());
        order.setSourceDraftId(draftId);
        order.setSubmitKey(key);
        order.setRequestHash(hash);
        order.setStatus(PENDING.name());
        order.setSubmittedAt(now());
        order.setUpdatedAt(order.getSubmittedAt());
        mapper.insertOrder(order);
        event(order.getId(), 1, actor, SUBMIT, null, PENDING, order.getSubmittedAt());
        return order;
    }

    private void event(long orderId, int sequence, RepairActor actor, Action action, Status from, Status to, LocalDateTime time) {
        Event event = new Event();
        event.setId(IdGeneratorUtil.nextLongId());
        event.setOrderId(orderId);
        event.setEventNo(sequence);
        event.setActorId(actor.id());
        event.setActorName(actor.name());
        event.setAction(action.name());
        event.setFromStatus(from == null ? null : from.name());
        event.setToStatus(to.name());
        event.setOccurredAt(time);
        mapper.insertEvent(event);
    }

    private void storePhoto(Long draftId, Long orderId, Photo photo, LocalDateTime time) {
        if (photo != null) {
            mapper.insertPhoto(IdGeneratorUtil.nextLongId(), draftId, orderId, photo, time);
        }
    }

    private static Photo requirePhoto(Photo photo) {
        if (photo == null) {
            throw new RepairException(404, "照片不可查看");
        }
        return photo;
    }

    private static PhotoInfo photoInfo(Photo photo) {
        return photo == null ? null : new PhotoInfo(photo.getContentType(), photo.getSizeBytes(), photo.getOriginalFilename());
    }

    private static DraftSaveResult draftSaved(Draft draft) {
        return new DraftSaveResult(Long.toString(draft.getId()), draft.getVersion(), instant(draft.getSavedAt()));
    }

    private static OrderSubmitResult directDuplicate(Order order, String requestHash) {
        if (!requestHash.equals(order.getRequestHash())) {
            throw new RepairException(40905, "本次请求内容已变更，请先到我的报修核对");
        }
        return submitted(order, true);
    }

    private static OrderSubmitResult submitted(Order order, boolean duplicate) {
        return new OrderSubmitResult(order.getOrderNo(), order.getStatus(), instant(order.getSubmittedAt()), duplicate);
    }

    private static OrderActionResult actionResult(String number, Status status, LocalDateTime time) {
        return new OrderActionResult(number, status.name(), instant(time));
    }

    private static RepairException stateConflict(Order order, int code, String message) {
        return new RepairException(code, message, Map.of("status", order.getStatus()));
    }

    private static List<Action> allowedActions(Order order, RepairActor actor) {
        if (!actor.operator()) {
            return List.of();
        }
        if (PENDING.name().equals(order.getStatus()) && StpUtil.hasPermission("repair:order:accept")) {
            return List.of(ACCEPT);
        }
        if (REPAIRING.name().equals(order.getStatus()) && Objects.equals(order.getAssigneeId(), actor.id())
            && StpUtil.hasPermission("repair:order:close")) {
            return List.of(COMPLETE, MARK_UNREPAIRABLE);
        }
        return List.of();
    }

    static boolean validTimeline(String status, List<Event> events) {
        List<Status> expected = new ArrayList<>(List.of(PENDING, REPAIRING));
        int count = switch (Status.valueOf(status)) {
            case PENDING -> 1;
            case REPAIRING -> 2;
            case COMPLETED, UNREPAIRABLE -> 3;
        };
        if (events.size() != count) {
            return false;
        }
        expected.add(Status.valueOf(status));
        List<Action> actions = List.of(SUBMIT, ACCEPT, COMPLETED.name().equals(status) ? COMPLETE : MARK_UNREPAIRABLE);
        for (int index = 0; index < count; index++) {
            Event item = events.get(index);
            String previous = index == 0 ? null : expected.get(index - 1).name();
            if (item.getEventNo() != index + 1 || !actions.get(index).name().equals(item.getAction())
                || !expected.get(index).name().equals(item.getToStatus()) || !Objects.equals(previous, item.getFromStatus())
                || item.getOccurredAt() == null || item.getActorName() == null) {
                return false;
            }
        }
        return true;
    }

    private static LocalDateTime now() {
        return utc(Instant.now().truncatedTo(ChronoUnit.MILLIS));
    }

    private static Instant instant(LocalDateTime utc) {
        return utc.toInstant(ZoneOffset.UTC);
    }

    private static LocalDateTime utc(Instant time) {
        return LocalDateTime.ofInstant(time, ZoneOffset.UTC);
    }

    record BusinessDay(LocalDate date, LocalDateTime start, LocalDateTime end) {

        static BusinessDay at(Instant instant) {
            LocalDate date = instant.atZone(BUSINESS_ZONE).toLocalDate();
            return new BusinessDay(date, RepairInput.businessMidnightUtc(date),
                RepairInput.businessMidnightUtc(date.plusDays(1)));
        }
    }
}
