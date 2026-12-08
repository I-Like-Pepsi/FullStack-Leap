package org.dromara.repair.domain;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.Instant;
import java.util.List;

/** 报修接口入参和响应。草稿 ID 以字符串传输以保留完整精度。 */
public final class RepairApi {

    private RepairApi() {
    }

    public enum Status { PENDING, REPAIRING, COMPLETED, UNREPAIRABLE }

    public enum Action { SUBMIT, ACCEPT, COMPLETE, MARK_UNREPAIRABLE }

    public enum PhotoAction { KEEP, REPLACE, REMOVE }

    public enum DeviceType { COMPUTER, MONITOR, PRINTER, PROJECTOR, OTHER }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Form extends RepairRows.FormFields {
        private String version;
        private String draftId;
        private String draftVersion;
        private String photoAction;
    }

    public record Completion(String repairResult, String repairNote) {
    }

    public record Unrepairable(String unrepairableReason) {
    }

    public record DraftSaveResult(String draftId, int version, Instant savedAt) {
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record DraftSummary(String draftId, int version, String deviceType, String deviceLocation,
                               String faultSummary, Instant savedAt) {
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record DraftDetail(String draftId, int version, Instant savedAt, String deviceType, String deviceLocation,
                              String faultDescription, String contactPhone, PhotoInfo photo) {
    }

    public record PhotoInfo(String contentType, int sizeBytes, String originalFilename) {
    }

    public record OrderSubmitResult(String orderNo, String status, Instant submittedAt, boolean duplicate) {
    }

    public record MineOrderRow(String orderNo, String deviceType, Instant submittedAt, String status) {
    }

    public record OperatorOrderRow(String orderNo, String deviceType, Instant submittedAt, String status,
                                   String deviceLocation, String reporterName) {
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record TimelineEvent(int eventNo, String action, String fromStatus, String toStatus,
                                String actorName, Instant occurredAt) {
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record OrderDetail(String orderNo, String deviceType, Instant submittedAt, String status,
                              String deviceLocation, String reporterName, String faultDescription, String contactPhone,
                              PhotoInfo photo, String assigneeName, String repairResult, String repairNote,
                              String unrepairableReason, List<Action> allowedActions, boolean timelineAvailable,
                              List<TimelineEvent> timeline) {
    }

    public record OrderActionResult(String orderNo, String status, Instant updatedAt) {
    }

    public record Overview(String businessDate, String timeZone, long todayNew, long pending, long repairing,
                           long completed, long unrepairable) {
    }
}
