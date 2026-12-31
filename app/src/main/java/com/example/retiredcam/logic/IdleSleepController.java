package com.example.retiredcam.logic;

/**
 * Pure state for the 60-second idle camera sleep. Sleep is suppressed while any camera or UI
 * workflow is active so the preview is never unbound mid-capture or over a blocking surface.
 */
public final class IdleSleepController {
    public static final long IDLE_TIMEOUT_MS = 60_000L;

    private boolean asleep;
    private boolean burstInProgress;
    private boolean screenFlashActive;
    private boolean permissionPanelVisible;
    private boolean guideDialogVisible;

    public void setBurstInProgress(boolean burstInProgress) {
        this.burstInProgress = burstInProgress;
    }

    public void setScreenFlashActive(boolean screenFlashActive) {
        this.screenFlashActive = screenFlashActive;
    }

    public void setPermissionPanelVisible(boolean permissionPanelVisible) {
        this.permissionPanelVisible = permissionPanelVisible;
    }

    public void setGuideDialogVisible(boolean guideDialogVisible) {
        this.guideDialogVisible = guideDialogVisible;
    }

    public boolean shouldScheduleTimeout() {
        return !asleep && !burstInProgress && !screenFlashActive
                && !permissionPanelVisible && !guideDialogVisible;
    }

    public boolean markAsleep() {
        if (!shouldScheduleTimeout()) {
            return false;
        }
        asleep = true;
        return true;
    }

    public void wake() {
        asleep = false;
    }

    public boolean isAsleep() {
        return asleep;
    }
}
