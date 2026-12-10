package com.pockyl.handson_letsdo.client;

import com.pockyl.diegesis.api.client.StationView;

/**
 * What the cook's model has in its hand while the station's own code moves it: a lid on its way off, a kettle lifted to pour, an
 * oven door as it drops. The library puts the model's hand on that node, by the grip its scene names for it ({@code player.grips}),
 * for as long as it is held here; the players around see it. One thing at a time: what was taken first keeps the hand.
 */
final class ModelHand {
    private String node = "";
    private String gesture = "";
    /** Seconds a thing taken for a time is still kept. */
    private float left;
    /** Kept for as long as its station says so, not for a time. */
    private boolean kept;

    /** Takes {@code id} now and keeps it for {@code seconds}: a thing a click sets going, quicker than a hand gets to it. */
    void take(StationView view, String id, float seconds) {
        if (!view.isFocused() || !node.isEmpty() && !node.equals(id) || kept) {
            return;
        }
        if (node.equals(id) || view.holdNode(id)) {
            node = id;
            left = Math.max(left, seconds);
        }
    }

    /**
     * Keeps {@code id} while {@code held} and lets go of it once it is not, with the lasting gesture {@code pose} (or none, "")
     * for as long: its pose is how the model stands meanwhile. True while the thing is in the hand.
     */
    boolean hold(StationView view, String id, boolean held, String pose) {
        if (!view.isFocused()) {
            forget();
            return false;
        }
        if (held && node.isEmpty() && view.holdNode(id)) {
            node = id;
            kept = true;
            gesture = pose;
            if (!pose.isEmpty()) {
                view.playGesture(pose);
            }
        } else if (!held && kept && node.equals(id)) {
            letGo(view);
        }
        return kept && node.equals(id);
    }

    /** Every frame: lets go of what was taken for a time once that time is up. */
    void frame(StationView view, float dt) {
        if (!view.isFocused()) {
            // Not this player's work, or they have left: the library let go of everything by itself.
            forget();
            return;
        }
        if (!node.isEmpty() && !kept) {
            left -= dt;
            if (left <= 0.0F) {
                letGo(view);
            }
        }
    }

    private void letGo(StationView view) {
        view.releaseNode();
        if (!gesture.isEmpty()) {
            view.stopGesture();
        }
        forget();
    }

    private void forget() {
        node = "";
        gesture = "";
        left = 0.0F;
        kept = false;
    }
}
