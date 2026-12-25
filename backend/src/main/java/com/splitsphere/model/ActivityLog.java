package com.splitsphere.model;

import java.sql.Timestamp;

public class ActivityLog {

    private long logId;
    private int householdId;
    private int actorId;
    private String entityType;
    private int entityId;
    private String actionType;
    private String summary;
    private String oldValuesJson;
    private String newValuesJson;
    private Timestamp createdAt;

    public ActivityLog() {
    }

    public ActivityLog(int householdId, int actorId, String entityType, int entityId,
                       String actionType, String summary, String oldValuesJson, String newValuesJson) {
        this.householdId = householdId;
        this.actorId = actorId;
        this.entityType = entityType;
        this.entityId = entityId;
        this.actionType = actionType;
        this.summary = summary;
        this.oldValuesJson = oldValuesJson;
        this.newValuesJson = newValuesJson;
    }

    public long getLogId() { return logId; }
    public void setLogId(long logId) { this.logId = logId; }

    public int getHouseholdId() { return householdId; }
    public void setHouseholdId(int householdId) { this.householdId = householdId; }

    public int getActorId() { return actorId; }
    public void setActorId(int actorId) { this.actorId = actorId; }

    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }

    public int getEntityId() { return entityId; }
    public void setEntityId(int entityId) { this.entityId = entityId; }

    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }

    public String getOldValuesJson() { return oldValuesJson; }
    public void setOldValuesJson(String oldValuesJson) { this.oldValuesJson = oldValuesJson; }

    public String getNewValuesJson() { return newValuesJson; }
    public void setNewValuesJson(String newValuesJson) { this.newValuesJson = newValuesJson; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}
