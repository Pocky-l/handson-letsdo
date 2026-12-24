package com.pockyl.handson_letsdo.client;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.DiegesisParticles;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.scene.Visual;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * What is in the palm bar's open shaker. An ingredient laid there falls in from above its mouth, bounces and lies on what is there
 * already, close under the rim, so that it is seen from every side the bar is opened from; what comes in a bucket or a bottle is tipped in
 * and is a liquid of its own colour, the pieces afloat on it. All of it hangs on the shaker's node and goes where the shaker goes. A
 * click on a piece or on the liquid takes that ingredient's stack back.
 */
final class PalmBarCup {
    /** The shaker's inside, its own pixels: the floor, the rim, and how far the liquid's node reaches up. */
    private static final float FLOOR = 5.0F;
    private static final float RIM = 8.0F;
    private static final float DEPTH = RIM - FLOOR;
    /** The counter's top, scene pixels. */
    private static final float COUNTER = 16.0F;

    /** Where the pieces lie, by how many there are: x, z and size of each; the later ones on the earlier ones. */
    private static final float[][][] PLACES = {
            {{0.0F, 0.0F, 1.25F}},
            {{0.95F, -0.7F, 1.05F}, {-0.95F, 0.7F, 1.05F}},
            {{1.15F, -1.0F, 0.95F}, {-1.15F, -0.9F, 0.95F}, {0.1F, 1.15F, 0.95F}},
            {{1.2F, -1.2F, 0.88F}, {-1.2F, 1.2F, 0.88F}, {-1.2F, -1.2F, 0.88F}, {1.2F, 1.2F, 0.88F}}};
    private static final float[] YAWS = {-14.0F, 11.0F, 6.0F, -9.0F};
    /** How high the lowest of them lies, by how many there are: a dry one deeper down is hidden by the wall nearest to the cook. */
    private static final float[] LOWEST = {6.4F, 6.8F, 6.9F, 6.9F};
    private static final float PILED = 0.35F;
    /** Pieces lie a little under the liquid's surface; it is no deeper than this. */
    private static final float SUNK = 0.1F;
    private static final float MOST_LIQUID = 1.9F;
    private static final float BUCKETFUL = 1.8F;
    private static final float BOTTLEFUL = 1.2F;
    private static final float RISE = 3.0F;
    /** How fast the pieces make room for another one. */
    private static final float SHIFT = 10.0F;

    private static final float DROP_FROM = 9.0F;
    private static final float DROP_TIME = 0.27F;
    private static final float BOUNCE_TIME = 0.2F;
    private static final float BOUNCE = 0.8F;
    private static final float SPIN = 150.0F;
    /** Things laid at once fall in one after the other. */
    private static final float STAGGER = 0.12F;
    private static final float HAND_SIZE = 4.0F;
    /** An item drawn as a visual is 8 pixels at scale 1, a block's icon half of a flat one in the slot. */
    private static final float MORE_FLAT = 0.375F;
    private static final float MORE_BLOCK = 0.2F;
    private static final Vector3f ICON_MIDDLE = new Vector3f(8.0F, 8.0F, 8.0F);

    private final Slot[] slots;
    private float level;

    /** One of the bar's slots as it is seen. */
    private static final class Slot {
        /** Which of the hand's and the falling nodes it moves, and how its piece is turned: it keeps them when the bar moves its stack. */
        final int own;
        ItemStack stack = ItemStack.EMPTY;
        /** Where its piece lies now, and its size. */
        float x;
        float y;
        float z;
        float size = 1.0F;
        /** Seconds since its piece was let go over the mouth, below 0 while it waits its turn; NaN once it lies. */
        float falling = Float.NaN;
        /** The same for one more of the stack. */
        float more = Float.NaN;
        /** Its container is being tipped; its liquid has run in. */
        KitchenMotions.Pour pour;
        boolean flowed;

        Slot(int own) {
            this.own = own;
        }

        boolean isLiquid() {
            return KitchenMotions.containerOf(stack).isPresent();
        }

        boolean isPiece() {
            return !stack.isEmpty() && !isLiquid();
        }
    }

    PalmBarCup(int size) {
        slots = new Slot[size];
        Arrays.setAll(slots, Slot::new);
    }

    /**
     * @param stacks what the bar's slots hold
     * @param seen   whether the shaker is open and stands: with its cap on, or while it pours, nothing in it is seen
     * @param quiet  what changed is just there: the station has only come into sight
     * @param rest   where the shaker stands, pixels from the counter's middle
     */
    void frame(StationView view, float dt, List<ItemStack> stacks, boolean seen, boolean quiet, Vector3f rest) {
        follow(stacks);
        int come = 0;
        for (int i = 0; i < slots.length; i++) {
            Slot slot = slots[i];
            ItemStack now = stacks.get(i);
            ItemStack before = slot.stack;
            boolean same = !now.isEmpty() && before.getItem() == now.getItem();
            boolean more = !same || now.getCount() > before.getCount();
            if (!same && !before.isEmpty()) {
                leave(view, slot, seen && !quiet && now.isEmpty());
            }
            slot.stack = now.copy();
            if (!now.isEmpty() && more && seen && !quiet) {
                enter(view, slot, same, come++, rest);
            } else if (slot.isLiquid() && slot.pour == null) {
                slot.flowed = true;
            }
        }
        if (!seen) {
            settle();
        }
        liquid(view, dt, seen, quiet);
        pieces(view, dt, seen, quiet);
    }

    /**
     * The bar may close the gap a stack leaves, or make room for one: what only moved to another of its slots is seen to stay where it is,
     * and neither falls in nor is poured again.
     */
    private void follow(List<ItemStack> stacks) {
        Slot[] before = slots.clone();
        Arrays.fill(slots, null);
        for (int i = 0; i < slots.length; i++) {
            if (!stacks.get(i).isEmpty() && before[i].stack.is(stacks.get(i).getItem())) {
                slots[i] = before[i];
                before[i] = null;
            }
        }
        for (int i = 0; i < slots.length; i++) {
            for (int j = 0; j < before.length && slots[i] == null && !stacks.get(i).isEmpty(); j++) {
                if (before[j] != null && before[j].stack.is(stacks.get(i).getItem())) {
                    slots[i] = before[j];
                    before[j] = null;
                }
            }
        }
        for (int i = 0; i < slots.length; i++) {
            for (int j = 0; j < before.length && slots[i] == null; j++) {
                slots[i] = before[j];
                before[j] = null;
            }
        }
    }

    /** A stack comes in, {@code same} for more of what lies there: the {@code k}th of those that come at once. */
    private void enter(StationView view, Slot slot, boolean same, int k, Vector3f rest) {
        NodeView hand = view.node("hand_" + slot.own).orElse(null);
        NodeView bar = view.node("bar").orElse(null);
        if (!slot.isLiquid()) {
            if (same) {
                slot.more = -k * STAGGER;
                showMore(view, slot);
            } else {
                slot.falling = -k * STAGGER;
            }
        } else if (hand == null || bar == null) {
            slot.flowed = true;
        } else if (slot.pour == null) {
            float height = COUNTER + RIM + 4.0F;
            Vector3f onto = bar.toScene(rest.x, rest.y, rest.z);
            Vector3f from = view.cursorOn(height).or(() -> FromPlayer.point(view, height, 0, 1))
                    .orElse(new Vector3f(onto.x, height + 4.0F, onto.z - 4.0F));
            ItemStack empty = KitchenMotions.containerOf(slot.stack).map(ItemStack::new).orElse(ItemStack.EMPTY);
            slot.pour = new KitchenMotions.Pour(hand, "bar_pour_" + slot.own, slot.stack, empty, KitchenLooks.liquidColor(slot.stack), from, onto,
                    () -> COUNTER + FLOOR + level, "brew", HAND_SIZE, -1.0F, 0.0F).lipAtLeast(COUNTER + RIM + 1.2F)
                    .onFlow(() -> slot.flowed = true);
        }
    }

    /** A slot's stack is gone or another one: {@code heard} when it was taken out of the open shaker. */
    private static void leave(StationView view, Slot slot, boolean heard) {
        if (heard && slot.isLiquid() && slot.flowed) {
            view.playSound(isBucket(slot.stack) ? SoundEvents.BUCKET_FILL : SoundEvents.BOTTLE_FILL, "shaker", 0.4F, 1.1F);
        }
        stopPour(slot);
        slot.flowed = false;
        slot.falling = Float.NaN;
        slot.more = Float.NaN;
    }

    private static void stopPour(Slot slot) {
        if (slot.pour != null) {
            slot.pour.stop();
            slot.pour = null;
        }
    }

    /** The cap goes on, or the scene is a new one: what is still on its way is in. */
    void settle() {
        for (Slot slot : slots) {
            stopPour(slot);
            slot.flowed = slot.isLiquid();
            slot.falling = Float.NaN;
            slot.more = Float.NaN;
        }
    }

    // What was poured in.

    private static boolean isBucket(ItemStack stack) {
        Optional<Item> container = KitchenMotions.containerOf(stack);
        return container.isPresent() && container.get() == Items.BUCKET;
    }

    private void liquid(StationView view, float dt, boolean seen, boolean quiet) {
        float wanted = 0.0F;
        int color = 0;
        int liquids = 0;
        for (Slot slot : slots) {
            if (slot.pour != null && !slot.pour.frame(view, dt)) {
                slot.pour = null;
            }
            if (slot.isLiquid() && slot.flowed) {
                wanted += isBucket(slot.stack) ? BUCKETFUL : BOTTLEFUL;
                int own = 0xFF000000 | KitchenLooks.liquidColor(slot.stack);
                liquids++;
                color = liquids == 1 ? own : KitchenLooks.mix(color, own, 1.0F / liquids);
            }
        }
        wanted = Math.min(MOST_LIQUID, wanted);
        level = quiet || !seen ? wanted : level < wanted ? Math.min(wanted, level + RISE * dt) : Math.max(wanted, level - 2.0F * RISE * dt);
        boolean shows = seen && level > 0.05F;
        int shown = color;
        view.node("brew").ifPresent(node -> {
            node.setVisible(shows);
            if (shows) {
                node.showLiquid(BowlMass.LIQUID, level / DEPTH);
                if (shown != 0) {
                    node.setLiquidColor(shown);
                }
            }
        });
        // Two liquids share the surface, a side for each to be taken back from.
        int k = 0;
        for (int i = 0; i < slots.length; i++) {
            boolean there = seen && slots[i].isLiquid() && slots[i].flowed;
            float aside = there && liquids > 1 ? k++ % 2 == 0 ? 1.25F : -1.25F : 0.0F;
            view.node("liquid_" + i).ifPresent(node -> {
                node.setVisible(there);
                // Its item is a speck that only carries the slot: no outline round that.
                node.setOutlined(false);
                node.moveTo(aside, 0.0F, 0.0F, 0.0F);
            });
        }
    }

    // What lies in it.

    private void pieces(StationView view, float dt, boolean seen, boolean quiet) {
        int count = (int) Arrays.stream(slots).filter(Slot::isPiece).count();
        int k = 0;
        for (int i = 0; i < slots.length; i++) {
            Slot slot = slots[i];
            NodeView node = view.node("item_" + i).orElse(null);
            if (node == null) {
                continue;
            }
            if (!slot.isPiece()) {
                node.setVisible(false);
                view.node("more_" + slot.own).ifPresent(more -> more.setVisible(false));
                continue;
            }
            float[] place = PLACES[Math.min(count, PLACES.length) - 1][Math.min(k, PLACES.length - 1)];
            float lies = Math.max(LOWEST[Math.min(count, LOWEST.length) - 1], FLOOR + level - SUNK) + PILED * k++;
            float way = quiet || !seen || !Float.isNaN(slot.falling) ? 1.0F : Math.min(1.0F, dt * SHIFT);
            slot.x = Mth.lerp(way, slot.x, place[0]);
            slot.y = Mth.lerp(way, slot.y, lies);
            slot.z = Mth.lerp(way, slot.z, place[1]);
            slot.size = Mth.lerp(way, slot.size, place[2]);
            boolean waits = slot.falling < 0.0F;
            float up = 0.0F;
            float turn = 0.0F;
            if (!Float.isNaN(slot.falling)) {
                float before = slot.falling;
                slot.falling += dt;
                up = height(slot.falling);
                turn = SPIN * Math.max(0.0F, 1.0F - slot.falling / DROP_TIME);
                land(view, slot, before, slot.falling);
                if (slot.falling > DROP_TIME + BOUNCE_TIME) {
                    slot.falling = Float.NaN;
                }
            }
            up += more(view, slot, dt, seen);
            node.setVisible(seen && !waits);
            node.moveTo(slot.x, slot.y + up, slot.z, 0.0F);
            node.rotateTo(0.0F, YAWS[slot.own % YAWS.length] + turn, 0.0F, 0.0F);
            node.scaleTo(slot.size, 0.0F);
        }
    }

    /** How high over its place a thing is, {@code t} seconds after it was let go: it falls, and bounces once. */
    private static float height(float t) {
        if (t < DROP_TIME) {
            float k = Math.max(0.0F, t) / DROP_TIME;
            return DROP_FROM * (1.0F - k * k);
        }
        return t < DROP_TIME + BOUNCE_TIME ? BOUNCE * Mth.sin(Mth.PI * (t - DROP_TIME) / BOUNCE_TIME) : 0.0F;
    }

    /** It hits the metal, or the liquid, between two frames. */
    private void land(StationView view, Slot slot, float before, float now) {
        if (before >= DROP_TIME || now < DROP_TIME) {
            return;
        }
        float pitch = 1.2F + 0.3F * view.level().getRandom().nextFloat();
        view.playSound(PotSounds.PLOP, "shaker", 0.35F, pitch);
        if (level > 0.3F) {
            view.node("brew").ifPresent(brew -> brew.ripple(slot.x, slot.z, 0.35F));
            view.spawnParticles(DiegesisParticles.DROPLET, "brew", 3, color());
        } else {
            view.playSound(SoundEvents.CHAIN_PLACE, "shaker", 0.25F, pitch + 0.4F);
        }
    }

    private int color() {
        return Arrays.stream(slots).filter(slot -> slot.isLiquid() && slot.flowed).findFirst()
                .map(slot -> 0xFF000000 | KitchenLooks.liquidColor(slot.stack)).orElse(0xFFFFFFFF);
    }

    /** One more of what lies there falls onto it and is one with it; the piece jumps at that. Returns how high. */
    private float more(StationView view, Slot slot, float dt, boolean seen) {
        NodeView node = view.node("more_" + slot.own).orElse(null);
        if (Float.isNaN(slot.more) || node == null) {
            if (node != null) {
                node.setVisible(false);
            }
            return 0.0F;
        }
        float before = slot.more;
        slot.more += dt;
        land(view, slot, before, slot.more);
        boolean falls = slot.more < DROP_TIME;
        float up = height(slot.more);
        node.setVisible(seen && falls && slot.more >= 0.0F);
        node.moveTo(slot.x, slot.y + 0.4F + up, slot.z, 0.0F);
        node.rotateTo(90.0F, 0.0F, SPIN * (1.0F - slot.more / DROP_TIME), 0.0F);
        if (slot.more > DROP_TIME + BOUNCE_TIME) {
            slot.more = Float.NaN;
        }
        return falls ? 0.0F : up;
    }

    private static void showMore(StationView view, Slot slot) {
        boolean block = ItemVoxels.icon(slot.stack).isEmpty();
        view.node("more_" + slot.own).ifPresent(node -> {
            node.setVisual(Visual.ofItem(slot.stack.getItem()).withAnchor(ICON_MIDDLE));
            node.scaleTo((block ? MORE_BLOCK : MORE_FLAT) * slot.size, 0.0F);
        });
    }
}
