package com.pockyl.handson_letsdo.client;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.DiegesisParticles;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Visual;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.handson_letsdo.station.Dish;
import com.pockyl.handson_letsdo.station.PalmBar;
import com.pockyl.handson_letsdo.station.PalmBarRecipes;
import com.pockyl.handson_letsdo.station.PalmBarStation;
import com.pockyl.handson_letsdo.station.Swings;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The palm bar at the station and in the world: an open shaker stands on the counter, its cap and an empty glass beside it. A cocktail's
 * ingredients go into the shaker ({@link PalmBarCup}). The cook takes it: the cap goes on and it follows the hand, up and down or from
 * side to side. Every time the hand turns back is a swing the server counts; the metal frosts over as the drink gets cold, and with the
 * last swing the shaker pours it into the glass, which is the cocktail's own from then on. A cook who holds on goes on with the next one.
 */
final class PalmBarBehavior implements StationBehavior {
    /**
     * Everything stands on the counter, in the block's own sides, pixels from the middle of its top; laid out so that the shaker and
     * the glass share no row and no column: neither hides the other from any side the bar is opened from.
     */
    private static final Vector3f SHAKER_REST = new Vector3f(2.0F, 0.0F, 3.0F);
    private static final Vector3f CAP_ON = new Vector3f(0.0F, 8.0F, 0.0F);
    private static final Vector3f CAP_REST = new Vector3f(4.0F, 0.0F, -4.4F);
    private static final float CAP_RATE = 6.0F;
    private static final float CAP_ARC = 4.0F;
    private static final Vector3f LIP = new Vector3f(-2.5F, 8.0F, 0.0F);
    private static final Vector3f GLASS = new Vector3f(-5.0F, 0.0F, -4.4F);
    private static final float GLASS_SCALE = 0.6F;

    /** The shaker in the hand: how high its foot is held, how far the hand takes it either way, how fast it follows. */
    private static final float HELD_HEIGHT = 3.0F;
    private static final float REACH = 3.5F;
    private static final float FOLLOW = 26.0F;
    private static final float LEAN = 7.0F;
    private static final float GRIP_RATE = 7.0F;
    /** A press shorter than this takes the shaker: it is shaken as the mouse goes, until the next click. */
    private static final float TAKE_CLICK = 0.3F;
    /** How others see it shaken: swings to and fro a second. */
    private static final float OTHERS_PACE = 3.2F;

    /** How fast the frost and the badge follow the count: one swing of eight in the half second until the next. */
    private static final float SHAKEN_RATE = 0.27F;

    private static final float POUR_COME = 0.2F;
    private static final float POUR_FLOW = 0.45F;
    private static final float POUR_BACK = 0.25F;
    private static final Vector3f POUR_AT = new Vector3f(2.1F, 13.8F, -4.4F);
    private static final float POUR_TILT = 105.0F;
    /** The glass becomes the cocktail's own with a little swell. */
    private static final float FILLED_SWELL = 0.12F;
    private static final float FILLED_TIME = 0.25F;
    /** What the bar holds as it comes into sight is there: only what changes later falls in, seconds. */
    private static final float SETTLED = 0.3F;

    private static final int FROST = 0xBFE0F5;
    private static final float FROST_RATE = 4.0F;
    /** Drinks whose icon shows more of their garnish than of the drink, by the path of their id. */
    private static final Map<String, Integer> DRINKS = Map.of("coconut_cocktail", 0xF4EBD8);
    private static final float DONE_SWELL = 0.35F;
    private static final float DONE_TIME = 0.6F;

    private final RecipeBook book = new RecipeBook(new PalmBarBook());
    private final StepBadge badge = new StepBadge(10, -10, false);
    private final UsableCache usable = new UsableCache();
    private final Swings swings = new Swings();
    private final PalmBarCup cup = new PalmBarCup(PalmBarStation.MOST_INGREDIENTS);
    private final PalmBarDrink drinkInGlass = new PalmBarDrink();
    private List<Dish> cocktails = List.of();
    private float time;
    private float readyAt;
    private float shownTurn = Float.NaN;

    /** The local cook's hand is on the shaker; a click took it, so the next click lets go; when and where the press began. */
    private boolean stroking;
    private boolean heldByClick;
    /** The hand has just let go: what the server still tells of its shaking is not another cook's. */
    private boolean justLetGo;
    private float strokeStart;
    private final Vector3f grabbed = new Vector3f(Float.NaN);
    private final Vector3f pointer = new Vector3f();
    /** Where the hand holds the shaker, pixels from its middle place; how far it is in a hand, 0 to 1. */
    private final Vector3f hand = new Vector3f();
    private float grip;
    private float othersPhase;
    /** How far the cocktail is shaken as it is shown, 0 to 1. */
    private float shaken;

    /** How far the cap is on, 0 beside the shaker to 1; how frosted the metal is shown; how long the shaker pours, NaN for not. */
    private float capped;
    private float frost;
    private float pourAge = Float.NaN;
    private int pourColor = 0xFFFFFFFF;
    private final Vector3f pourFrom = new Vector3f();
    private Item shownDrink;
    private float doneAt = -10.0F;

    PalmBarBehavior(StationView view) {
    }

    static List<ItemStack> ingredientsOf(StationView view) {
        List<ItemStack> stacks = new ArrayList<>(PalmBarStation.MOST_INGREDIENTS);
        for (int i = 0; i < PalmBarStation.MOST_INGREDIENTS; i++) {
            stacks.add(view.state().getItem(SlotRef.of(PalmBarStation.INGREDIENTS, i)));
        }
        return stacks;
    }

    @Override
    public void onSceneReady(StationView view) {
        badge.ready(view);
        view.node("book_open").ifPresent(node -> node.setPainter(book));
        view.node("glass").ifPresent(node -> node.setPainter(drinkInGlass));
        cocktails = PalmBarRecipes.all(view.level());
        shownTurn = Float.NaN;
        shownDrink = null;
        cup.settle();
        capped = 0.0F;
        pourAge = Float.NaN;
        readyAt = time;
        frame(view, 0.0F);
    }

    @Override
    public void onOpen(StationView view) {
        cocktails = PalmBarRecipes.all(view.level());
        usable.clear();
        view.setInventoryFilter(stack -> usable.test(stack, it -> isWanted(ingredientsOf(view), it)));
        book.opened(view);
    }

    /** What a cocktail still takes, and more of what is in the shaker already. */
    private boolean isWanted(List<ItemStack> lying, ItemStack stack) {
        return lying.stream().anyMatch(there -> there.getCount() < there.getMaxStackSize() && ItemStack.isSameItemSameComponents(there, stack))
                || PalmBarRecipes.goesWith(cocktails, lying, stack);
    }

    @Override
    public void onClose(StationView view) {
        letGo();
        book.shut(view);
    }

    private void letGo() {
        justLetGo |= stroking || heldByClick;
        stroking = false;
        heldByClick = false;
        swings.reset();
        grabbed.set(Float.NaN);
    }

    // Clicks.

    @Override
    public void onEvent(StationView view, SceneEvent event) {
        if (event instanceof SceneEvent.Stroke stroke && "shaker".equals(stroke.node())) {
            switch (stroke.phase()) {
                case START -> {
                    stroking = true;
                    pointer.set(stroke.point());
                    if (!heldByClick) {
                        strokeStart = time;
                        grabbed.set(pointer);
                        swings.reset();
                        view.playSound(SoundEvents.CHAIN_STEP, "shaker", 0.3F, 1.5F);
                    }
                }
                case MOVE -> {
                    pointer.set(stroke.point());
                    if (stroking && swings.report(pointer.x, pointer.y) && !isPouring()) {
                        view.sendAction(PalmBarStation.ACTION_SWING, new CompoundTag());
                        rattle(view, 0.4F);
                    }
                }
                case END -> {
                    if (heldByClick) {
                        letGo();
                    } else if (time - strokeStart < TAKE_CLICK) {
                        heldByClick = true;
                        view.holdStroke();
                    } else {
                        letGo();
                    }
                }
                default -> {
                }
            }
        } else if (event instanceof SceneEvent.Click click && "book_open".equals(click.node())) {
            book.click(view, click.button());
        } else if (event instanceof SceneEvent.Click click && click.button() == 0
                && ("glass".equals(click.node()) || "preview".equals(click.node())) && !drink(view).isEmpty()) {
            view.sendAction(PalmBarStation.ACTION_TAKE, new CompoundTag());
        }
    }

    @Override
    public boolean onKey(StationView view, int keyCode, int scanCode, int modifiers) {
        return book.key(view, keyCode, modifiers);
    }

    @Override
    public boolean onChar(StationView view, char character, int modifiers) {
        return book.typed(view, character);
    }

    @Override
    public boolean onScroll(StationView view, String node, double amount) {
        return "book_open".equals(node) && book.scroll(amount);
    }

    @Override
    public boolean onItemClick(StationView view, String node, ItemStack stack, int button, boolean shift) {
        if ("book_open".equals(node)) {
            book.click(view, button);
            return true;
        }
        return false;
    }

    // What everybody sees happen.

    @Override
    public void onEffect(StationView view, ResourceLocation effect, String node, CompoundTag data) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(data.getString(PalmBarStation.ITEM)));
        if (PalmBarStation.EFFECT_MIXED.equals(effect)) {
            pourAge = 0.0F;
            Integer known = DRINKS.get(BuiltInRegistries.ITEM.getKey(item).getPath());
            pourColor = 0xFF000000 | (known != null ? known : FoodColors.main(new ItemStack(item)));
            pourFrom.set(shakerPlace());
        } else if (PalmBarStation.EFFECT_TAKEN.equals(effect)) {
            view.playSound(SoundEvents.GLASS_HIT, "glass", 0.35F, 1.5F);
        }
    }

    /** The shaker is over the glass: it is not shaken now. */
    private boolean isPouring() {
        return !Float.isNaN(pourAge) && pourAge < POUR_COME + POUR_FLOW;
    }

    /** The ice and the drink knock about in the metal. */
    private static void rattle(StationView view, float volume) {
        float pitch = 1.3F + 0.4F * view.level().getRandom().nextFloat();
        view.playSound(SoundEvents.GLASS_STEP, "shaker", volume, pitch);
        view.playSound(SoundEvents.CHAIN_STEP, "shaker", volume * 0.45F, pitch + 0.3F);
    }

    // Each frame.

    @Override
    public void frame(StationView view, float dt) {
        time += dt;
        boolean stands = PalmBar.of(view.level().getBlockEntity(view.pos())) != null && PalmBarStation.isCounterFree(view.level(), view.pos());
        view.node("bar").ifPresent(node -> node.setVisible(stands));
        turnToBlock(view);
        CompoundTag data = view.state().data();
        List<ItemStack> lying = ingredientsOf(view);
        boolean making = data.contains(PalmBarStation.MAKING);
        float told = data.getFloat(PalmBarStation.SHAKEN);
        // The bar counts five shakes: what they show grows evenly from one to the next.
        shaken = told < shaken ? told : Math.min(told, shaken + dt * SHAKEN_RATE);
        if (!view.isFocused() && (stroking || heldByClick)) {
            letGo();
        }
        justLetGo &= data.getBoolean(PalmBarStation.SHAKING);
        boolean others = !stroking && !justLetGo && data.getBoolean(PalmBarStation.SHAKING);
        boolean pouring = !Float.isNaN(pourAge);
        shaker(view, dt, others, shaken, !pouring && (stroking || others || making && told > 0.0F));
        cup.frame(view, dt, lying, capped < 1.0F && Float.isNaN(pourAge), time - readyAt < SETTLED, SHAKER_REST);
        glass(view);
        book.frame(view, dt);
        float appear = RecipeBook.appear(view);
        StepBadge.Step step = step(view, lying, making, shaken);
        badge.show(view, view.isInUse() && RecipeBook.isWorkedAt(view) && appear > RecipeBook.SPECK && step != null, step,
                StepBadge.Extras.NONE, time);
        badge.scale(view, appear * badgeSwell());
    }

    /** What stands on the counter keeps the block's sides, whichever side the cook opens it from. */
    private void turnToBlock(StationView view) {
        BlockState state = view.level().getBlockState(view.pos());
        Direction block = state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING)
                : Direction.NORTH;
        float turn = view.facing().toYRot() - block.toYRot();
        if (turn != shownTurn) {
            shownTurn = turn;
            view.node("bar").ifPresent(node -> node.rotateTo(0.0F, turn, 0.0F, 0.0F));
        }
    }

    private static ItemStack drink(StationView view) {
        return view.state().getItem(PalmBarStation.COCKTAIL_SLOT);
    }

    // The shaker.

    private Vector3f shakerPlace() {
        float g = KitchenMotions.smooth(grip);
        return new Vector3f(SHAKER_REST).add(hand.x * g, (HELD_HEIGHT + hand.y) * g, hand.z * g);
    }

    /**
     * At rest on the counter; in a hand it follows it, as soon as its cap is on ({@code shut}: it is to be on); with the drink shaken it
     * pours, whoever holds it.
     */
    private void shaker(StationView view, float dt, boolean others, float shaken, boolean shut) {
        NodeView shaker = view.node("shaker").orElse(null);
        NodeView cap = view.node("cap").orElse(null);
        if (shaker == null || cap == null) {
            return;
        }
        float before = capped;
        // It stays on until the shaker stands again.
        boolean on = Float.isNaN(pourAge) && (shut || grip > 0.0F);
        capped = Mth.clamp(capped + (on ? dt : -dt) * CAP_RATE, 0.0F, 1.0F);
        if (before < 1.0F && capped >= 1.0F) {
            view.playSound(SoundEvents.CHAIN_PLACE, "shaker", 0.35F, 1.6F);
        }
        boolean held = (stroking || others) && capped >= 1.0F;
        grip = held ? Math.min(1.0F, grip + dt * GRIP_RATE) : Math.max(0.0F, grip - dt * GRIP_RATE);
        Vector3f wanted = new Vector3f();
        if (stroking && Float.isFinite(grabbed.x)) {
            wanted.set(pointer).sub(grabbed);
            wanted.z = 0.0F;
            // The way the hand goes across the screen, in the counter's own sides.
            wanted.rotateY(-shownTurn * Mth.DEG_TO_RAD);
            float length = wanted.length();
            if (length > REACH) {
                wanted.mul(REACH / length);
            }
        } else if (others) {
            float last = Mth.sin(othersPhase);
            othersPhase += dt * OTHERS_PACE * Mth.TWO_PI;
            wanted.y = REACH * 0.7F * Mth.sin(othersPhase);
            if (last * Mth.sin(othersPhase) < 0.0F) {
                rattle(view, 0.25F);
            }
        }
        hand.lerp(wanted, Math.min(1.0F, dt * FOLLOW));

        Vector3f at = shakerPlace();
        float g = KitchenMotions.smooth(grip);
        float tilt = -hand.x * LEAN * g + (grip > 0.0F ? 10.0F * g : 0.0F);
        float nod = hand.z * LEAN * g;
        if (!Float.isNaN(pourAge)) {
            pourAge += dt;
            float come = KitchenMotions.smooth(Math.min(1.0F, pourAge / POUR_COME));
            float back = KitchenMotions.smooth(Mth.clamp((pourAge - POUR_COME - POUR_FLOW) / POUR_BACK, 0.0F, 1.0F));
            at = new Vector3f(pourFrom).lerp(POUR_AT, come).lerp(at, back);
            tilt = Mth.lerp(back, POUR_TILT * come, tilt);
            nod *= back;
            if (pourAge > POUR_COME && pourAge < POUR_COME + POUR_FLOW) {
                stream(view, at, tilt);
            } else if (back >= 1.0F) {
                pourAge = Float.NaN;
                doneAt = time;
                view.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), "glass", 0.3F, 1.26F);
                view.spawnParticles(DiegesisParticles.GLINT, "glass", 5, pourColor);
            }
        }
        shaker.moveTo(at.x, at.y, at.z, 0.0F);
        shaker.rotateTo(nod, 0.0F, tilt, 0.0F);
        frost += (shaken * capped - frost) * Math.min(1.0F, dt * FROST_RATE);
        shaker.setTint(frosted(frost));
        // Outlined to be taken, with its cap on when there is something in it; in the hand it needs none.
        boolean outlined = grip == 0.0F && Float.isNaN(pourAge) && shaker.isHovered();
        shaker.setOutlined(outlined);
        cap.setOutlined(outlined && capped >= 1.0F);
        // The cap is a child of the counter: it goes over from its place to the shaker, and along with it by hand once it is on.
        float k = KitchenMotions.smooth(capped);
        Vector3f over = new Vector3f(CAP_ON).rotateZ(tilt * Mth.DEG_TO_RAD).rotateX(nod * Mth.DEG_TO_RAD).add(at);
        Vector3f lid = new Vector3f(CAP_REST).lerp(over, k).add(0.0F, CAP_ARC * Mth.sin(Mth.PI * k), 0.0F);
        cap.moveTo(lid.x, lid.y, lid.z, 0.0F);
        cap.rotateTo(nod * k, 0.0F, tilt * k, 0.0F);
        cap.setTint(frosted(frost));
    }

    /** The drink runs out of the tilted shaker's mouth into the glass. */
    private void stream(StationView view, Vector3f at, float tilt) {
        NodeView bar = view.node("bar").orElse(null);
        if (bar == null) {
            return;
        }
        Vector3f lip = new Vector3f(LIP).rotateZ(tilt * Mth.DEG_TO_RAD).add(at);
        Vector3f land = new Vector3f(GLASS).add(0.0F, 5.0F * GLASS_SCALE, 0.0F);
        view.pourStream("bar_pour", bar.toScene(lip.x, lip.y, lip.z), bar.toScene(land.x, land.y, land.z), pourColor, 0.5F, "fill");
    }

    /** The metal frosts over as the ice in it is shaken. */
    private static int frosted(float shaken) {
        float k = Mth.clamp(shaken, 0.0F, 1.0F);
        int r = Math.round(Mth.lerp(k, 255.0F, FROST >> 16 & 0xFF));
        int g = Math.round(Mth.lerp(k, 255.0F, FROST >> 8 & 0xFF));
        int b = Math.round(Mth.lerp(k, 255.0F, FROST & 0xFF));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /**
     * The glass stands there empty and is nothing to click; the drink rises in it as it is poured, and then it is the cocktail's own,
     * Beach Party's as it is put down in the world, for all that wait.
     */
    private void glass(StationView view) {
        NodeView glass = view.node("glass").orElse(null);
        if (glass == null) {
            return;
        }
        ItemStack drink = drink(view);
        boolean first = !Float.isNaN(pourAge) && drink.getCount() <= 1;
        float flowed = first ? Mth.clamp((pourAge - POUR_COME) / POUR_FLOW, 0.0F, 1.0F) : 1.0F;
        boolean full = !drink.isEmpty() && flowed >= 1.0F;
        view.node("fill").ifPresent(fill -> {
            boolean rises = first && !full && flowed > 0.0F;
            fill.setVisible(rises);
            if (rises) {
                fill.showLiquid(BowlMass.LIQUID, 0.1F + 0.7F * flowed);
                fill.setLiquidColor(pourColor);
            }
        });
        Item shown = full ? drink.getItem() : null;
        if (shownDrink != shown) {
            shownDrink = shown;
            BlockState poured = shown instanceof BlockItem block ? block.getBlock().defaultBlockState() : null;
            // Without one of its own the node shows the scene's, the empty glass.
            glass.setVisual(shown == null ? null : poured != null ? Visual.ofBlock(poured) : Visual.ofItem(shown));
            drinkInGlass.show(poured);
        }
        glass.setEnabled(full);
        glass.setOutlined(full && glass.isHovered());
        glass.setTooltip(full ? drink.getHoverName() : null);
        float since = first && full ? pourAge - POUR_COME - POUR_FLOW : FILLED_TIME;
        glass.scaleTo(GLASS_SCALE * (1.0F + FILLED_SWELL * Mth.sin(Mth.PI * Math.min(1.0F, since / FILLED_TIME))), 0.0F);
    }

    // The badge.

    /**
     * What the badge shows: the shaker to take while a cocktail lies ready to be shaken (the cocktail once it is shaken), how far it is,
     * how many wait and how many the counter still makes; the cocktail that waits, to be taken; an ingredient the one begun still
     * lacks, blinking while the cook has none. An empty counter needs nothing: the book tells what to lay out.
     */
    private StepBadge.Step step(StationView view, List<ItemStack> lying, boolean making, float shaken) {
        ItemStack drink = drink(view);
        if (making) {
            ItemStack made = new ItemStack(BuiltInRegistries.ITEM.get(
                    ResourceLocation.tryParse(view.state().data().getString(PalmBarStation.MAKING))));
            int sets = lying.stream().filter(stack -> !stack.isEmpty()).mapToInt(ItemStack::getCount).min().orElse(1);
            return new StepBadge.Step(made, grip > 0.5F ? null : StepBadge.Glyph.SHAKER, false, drink.getCount(), sets, shaken, 0, false,
                    made.getHoverName());
        }
        if (!drink.isEmpty()) {
            return new StepBadge.Step(drink, null, false, drink.getCount(), 0, Float.NaN, 0, false, drink.getHoverName());
        }
        Ingredient missing = missing(lying);
        if (missing == null) {
            return null;
        }
        ItemStack icon = missing.getItems()[0];
        return new StepBadge.Step(icon, null, StepBadge.lacks(missing), 0, 0, Float.NaN, 0, false, icon.getHoverName());
    }

    /** What the first cocktail that uses everything on the counter still lacks; null for an empty counter or no such cocktail. */
    private Ingredient missing(List<ItemStack> lying) {
        List<ItemStack> there = lying.stream().filter(stack -> !stack.isEmpty()).toList();
        if (there.isEmpty()) {
            return null;
        }
        for (Dish cocktail : cocktails) {
            List<Ingredient> open = new ArrayList<>(cocktail.ingredients());
            boolean uses = true;
            for (ItemStack stack : there) {
                Ingredient taken = open.stream().filter(ingredient -> ingredient.test(stack)).findFirst().orElse(null);
                uses &= taken != null && open.remove(taken);
            }
            if (uses && !open.isEmpty() && open.get(0).getItems().length > 0 && !open.get(0).getItems()[0].is(Items.BARRIER)) {
                return open.get(0);
            }
        }
        return null;
    }

    /** How much bigger the badge is drawn now: a swell as a cocktail gets done. */
    private float badgeSwell() {
        float since = time - doneAt;
        return since >= 0.0F && since < DONE_TIME ? 1.0F + DONE_SWELL * Mth.sin(Mth.PI * since / DONE_TIME) : 1.0F;
    }

    @Override
    public void onStateChanged(StationView view, StationState.Changes changes) {
        // Everything else is read each frame; what goes with the ingredients is asked anew as they change.
        usable.clear();
    }
}
