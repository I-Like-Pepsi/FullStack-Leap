package org.dromara.repair.domain;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 报修模块的数据库行。时间字段统一使用 UTC。 */
public final class RepairRows {

    private RepairRows() {
    }

    @Data
    public static class FormFields {
        private String deviceType;
        /** 设备上发生故障的部件或区域，沿用现有接口和存储字段名。 */
        private String deviceLocation;
        private String faultDescription;
        private String contactPhone;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Draft extends FormFields {
        private long id;
        private long reporterId;
        private String draftKey;
        private String state;
        private int version;
        private LocalDateTime createdAt;
        private LocalDateTime savedAt;
        private LocalDateTime finalizedAt;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Order extends FormFields {
        private long id;
        private String orderNo;
        private long reporterId;
        private String reporterName;
        private Long sourceDraftId;
        private String submitKey;
        private String requestHash;
        private String status;
        private Long assigneeId;
        private String assigneeName;
        private String repairResult;
        private String repairNote;
        private String unrepairableReason;
        private LocalDateTime submittedAt;
        private LocalDateTime updatedAt;
    }

    /** 列表查询条件，提交时间边界已转换为 UTC。 */
    public record OrderFilter(Long owner, String deviceType, String status, String reporterName,
                              LocalDateTime fromInclusive, LocalDateTime toExclusive, boolean ascending) {
    }

    @Data
    public static class Event {
        private long id;
        private long orderId;
        private int eventNo;
        private String action;
        private String fromStatus;
        private String toStatus;
        private long actorId;
        private String actorName;
        private LocalDateTime occurredAt;
    }

    @Data
    public static class Photo {
        private String originalFilename;
        private String contentType;
        private int sizeBytes;
        private byte[] content;
    }

    @Data
    public static class Counts {
        private long todayNew;
        private long pending;
        private long repairing;
        private long completed;
        private long unrepairable;
    }
}
