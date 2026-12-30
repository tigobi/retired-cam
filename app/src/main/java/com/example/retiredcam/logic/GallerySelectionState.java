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

    public boolean isActive() {
        return active;
    }

    /**
     * Enters selection mode with a long-pressed photo selected immediately.
     */
    public void enterWith(int position) {
        active = true;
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
        selectedPositions.clear();
    }

    public void exit() {
        active = false;
        selectedPositions.clear();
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
