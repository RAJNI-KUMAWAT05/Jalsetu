package com.jalsetu.common;

public final class Enums {
    private Enums() {}

    public enum RoleName {
        ADMIN, CITIZEN, FIELD_OFFICER
    }

    public enum WaterBodyType {
        LAKE, RESERVOIR, POND
    }

    public enum PollutionCategory {
        SEWAGE_DISCHARGE,
        GARBAGE_DUMPING,
        WATER_DISCOLORATION,
        UNUSUAL_ODOUR,
        OTHER
    }

    public enum Severity {
        LOW, MEDIUM, HIGH, CRITICAL
    }

    public enum ReportStatus {
        SUBMITTED,
        PENDING_REVIEW,
        VERIFIED,
        REJECTED,
        INSPECTION_ASSIGNED,
        ACTION_IN_PROGRESS,
        RESOLVED
    }

    public enum InspectionStatus {
        ASSIGNED, IN_PROGRESS, READY_FOR_REVIEW, INFO_REQUESTED, COMPLETED, APPROVED, CLOSED, CANCELLED
    }

    public enum ActionStatus {
        PENDING, IN_PROGRESS, COMPLETED, INFO_REQUESTED, REJECTED, APPROVED
    }

    public enum Priority {
        LOW, MEDIUM, HIGH
    }

    public enum DataSourceType {
        SIMULATED, MANUAL_LAB, FIELD_SENSOR, AUTHORITY_VERIFIED
    }

    public enum WaterQualityParameter {
        PH("pH"),
        DISSOLVED_OXYGEN("mg/L"),
        BOD("mg/L"),
        COD("mg/L"),
        TURBIDITY("NTU"),
        NITRATE("mg/L"),
        PHOSPHATE("mg/L");

        private final String defaultUnit;

        WaterQualityParameter(String defaultUnit) {
            this.defaultUnit = defaultUnit;
        }

        public String getDefaultUnit() {
            return defaultUnit;
        }
    }

    public enum ParameterStatus {
        WITHIN_RANGE, MONITOR, CRITICAL
    }

    public enum RiskCategory {
        HIGH, MEDIUM, LOW
    }

    public enum NotificationType {
        USER_REGISTERED,
        REPORT_SUBMITTED,
        REPORT_STATUS_CHANGED,
        REPORT_VERIFIED,
        REPORT_REJECTED,
        INSPECTION_ASSIGNED,
        INSPECTION_UPDATED,
        ACTION_UPDATED,
        ISSUE_RESOLVED,
        RESOLUTION_REQUESTED,
        INSPECTION_REVIEW,
        ACTION_ASSIGNED,
        ACTION_REVIEW,
        DEADLINE_REMINDER,
        HOTSPOT_ALERT,
        WATER_QUALITY_ALERT,
        CLEANUP_REVIEWED,
        REWARD_CREDITED
    }

    public enum EntityType {
        REPORT, INSPECTION, CORRECTIVE_ACTION, CLEANUP
    }

    public enum EvidenceType {
        REPORT, INSPECTION, CORRECTIVE_ACTION, RESOLUTION
    }
}
