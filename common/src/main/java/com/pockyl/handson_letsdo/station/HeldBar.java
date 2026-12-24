package com.pockyl.handson_letsdo.station;

/**
 * What the station adds to Beach Party's palm bar ({@code PalmBarMixin}): while a cook is at it the bar does not shake by itself, it
 * waits for the shaker in the cook's hand; and a cocktail the cook has shaken is made by the bar's own tick.
 */
public interface HeldBar extends CauldronTold {
    @Override
    default boolean handson$tells() {
        return PalmBarStation.isRegistered();
    }

    /** The bar waits for the hand up to this game time; the logic says it anew every tick a cook is there. */
    void handson$waitUntil(long gameTime);

    /** Runs the bar's own tick once, whoever is at it. */
    void handson$tickOnce();
}
