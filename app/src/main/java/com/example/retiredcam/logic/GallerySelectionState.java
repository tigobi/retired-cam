package com.example.retiredcam.logic;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Pure session state for the gallery's unified multi-select mode. Selected positions keep their
 * insertion order so the grid badge can show a stable 1-based selection index. Share and delete
 * accept any non-empty selection; editorial collage generation requires 4-6 photos.
 */
public final class GallerySelectionState {
    public static final int COLLAGE_MIN_PHOTOS = 4;
    public static final int COLLAGE_MAX_PHOTOS = 6;

    private boolean active;
    private final LinkedHashSet<Integer> selectedPositions = new LinkedHashSet<>();
    private final LinkedHashSet<Integer> rangeBasePositions = new LinkedHashSet<>();
    private boolean rangeDragging;
    private int rangeAnchor = -1;
    private int rangeCurrent = -1;

    public boolean isActive() {
        return active;
    }

    /**
     * Enters selection mode with a long-pressed photo selected immediately.
     */
    public void enterWith(int position) {
        active = true;
        clearRangeState();
        selectedPositions.clear();
        if (position >= 0) {
            selectedPositions.add(position);
        }
    }

    /**
     * Enters selection mode from the top-bar SELECT button with nothing selected yet.
     */
    public void enterEmpty() {
        active = true;
        clearRangeState();
        selectedPositions.clear();
    }

    public void exit() {
        active = false;
        clearRangeState();
        selectedPositions.clear();
    }

    private void clearRangeState() {
        rangeDragging = false;
        rangeAnchor = -1;
        rangeCurrent = -1;
        rangeBasePositions.clear();
    }

    /**
     * Starts a long-press drag range from {@code anchorPosition}. In inactive state this enters
     * selection mode with the anchor selected; while already selecting, existing selections are
     * kept as the base and the dragged range is added without clearing them.
     */
    public void beginRangeSelection(int anchorPosition) {
        if (anchorPosition < 0) {
            return;
        }
        if (!active) {
            active = true;
            selectedPositions.clear();
        }
        rangeBasePositions.clear();
        rangeBasePositions.addAll(selectedPositions);
        rangeAnchor = anchorPosition;
        rangeCurrent = anchorPosition;
        rangeDragging = true;
        applyRangeSelection();
    }

    /**
     * Moves the drag end to {@code currentPosition}. The contiguous range between anchor and
     * current is rebuilt over the pre-drag base, so dragging back shrinks previously added cells
     * without dropping selections that existed before this drag started.
     */
    public void updateRangeSelection(int currentPosition) {
        if (!rangeDragging || currentPosition < 0) {
            return;
        }
        rangeCurrent = currentPosition;
        applyRangeSelection();
    }

    public void endRangeSelection() {
        rangeDragging = false;
        rangeAnchor = -1;
        rangeCurrent = -1;
        rangeBasePositions.clear();
    }

    public boolean isRangeDragging() {
        return rangeDragging;
    }

    public int getRangeAnchor() {
        return rangeAnchor;
    }

    public int getRangeCurrent() {
        return rangeCurrent;
    }

    private void applyRangeSelection() {
        selectedPositions.clear();
        selectedPositions.addAll(rangeBasePositions);
        int start = Math.min(rangeAnchor, rangeCurrent);
        int end = Math.max(rangeAnchor, rangeCurrent);
        for (int position = start; position <= end; position++) {
            selectedPositions.add(position);
        }
    }

    /**
     * Adds a valid position in selection mode without changing its order if already selected.
     */
    public void select(int position) {
        if (active && position >= 0) {
            selectedPositions.add(position);
        }
    }

    /**
     * Toggles a position in selection mode. Returns true when the position ends up selected.
     */
    public boolean toggle(int position) {
        if (!active || position < 0) {
            return false;
        }
        if (selectedPositions.contains(position)) {
            selectedPositions.remove(position);
            return false;
        }
        selectedPositions.add(position);
        return true;
    }

    public boolean isSelected(int position) {
        return selectedPositions.contains(position);
    }

    /**
     * 1-based selection order for the grid badge, or 0 when unselected.
     */
    public int getBadgeOrder(int position) {
        int order = 1;
        for (Integer selected : selectedPositions) {
            if (selected != null && selected == position) {
                return order;
            }
            order++;
        }
        return 0;
    }

    public int getCount() {
        return selectedPositions.size();
    }

    public List<Integer> getSelectedPositions() {
        return new ArrayList<>(selectedPositions);
    }

    public boolean isShareEnabled() {
        return active && !selectedPositions.isEmpty();
    }

    public boolean isDeleteEnabled() {
        return active && !selectedPositions.isEmpty();
    }

    public boolean isCollageEligible() {
        return active && selectedPositions.size() >= COLLAGE_MIN_PHOTOS
                && selectedPositions.size() <= COLLAGE_MAX_PHOTOS;
    }
}
