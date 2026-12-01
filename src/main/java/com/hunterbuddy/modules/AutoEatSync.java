package com.hunterbuddy.modules;

import com.hunterbuddy.util.QuietClicks;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import com.hunterbuddy.HunterBuddyAddon;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.player.AutoEat;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.SlotUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

public class AutoEatSync extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> hungerThreshold = sgGeneral.add(new DoubleSetting.Builder()
        .name("hunger-threshold")
        .description("Eat when the hunger bar falls to or below this many half-drumsticks.")
        .defaultValue(17.5)
        .min(0.0)
        .sliderRange(0.0, 20.0)
        .build()
    );

    private final Setting<Double> healthThreshold = sgGeneral.add(new DoubleSetting.Builder()
        .name("health-threshold")
        .description("Also eat when health falls to or below this many health points (2 points = 1 heart), and treats health at or below this as critical for the combat gate.")
        .defaultValue(6.0)
        .min(0.0)
        .sliderRange(0.0, 20.0)
        .build()
    );

    private final Setting<Double> emergencyHealth = sgGeneral.add(new DoubleSetting.Builder()
        .name("emergency-health")
        .description("At or below this many health points (2 points = 1 heart), eat no matter what: collisions, low flight speed and KillAuraPlus no longer hold back or cut the meal, even once health climbs back above this during it. An enchanted golden apple is eaten first, before any other food. For up to 2 seconds while the meal lasts, Baritone keeps steering in flight but lights no rocket, and stops completely on the ground, in lava or in water; in lava only while the meal is an enchanted golden apple, the one that gives fire resistance.")
        .defaultValue(8.0)
        .min(0.0)
        .sliderRange(0.0, 20.0)
        .build()
    );

    private final Setting<Double> emergencyDrop = sgGeneral.add(new DoubleSetting.Builder()
        .name("emergency-drop")
        .description("Health lost within the last 2 seconds that counts as an emergency on its own, whatever health is left. Taking this much damage that fast means the meal stops being cut by collisions, low flight speed and KillAuraPlus straight away, instead of waiting for health to fall to emergency-health.")
        .defaultValue(4.0)
        .min(0.0)
        .sliderRange(0.0, 20.0)
        .build()
    );

    private final Setting<Integer> fetchSlot = sgGeneral.add(new meteordevelopment.meteorclient.settings.IntSetting.Builder()
        .name("fetch-slot")
        .description("Which hotbar slot food from the inventory is brought into, 1 to 9. Whatever sits there is exchanged with it and put back afterwards, so a full hotbar is no longer a reason to starve.")
        .defaultValue(9)
        .min(1)
        .max(9)
        .sliderRange(1, 9)
        .build()
    );

    private final Setting<Boolean> gapsOnly = sgGeneral.add(new BoolSetting.Builder()
        .name("gaps-only")
        .description("Only eat golden apples and enchanted golden apples. Off, any food counts.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> respectAutoEatBlacklist = sgGeneral.add(new BoolSetting.Builder()
        .name("respect-autoeat-blacklist")
        .description("Skip food items blacklisted in Meteor's AutoEat module.")
        .defaultValue(true)
        .visible(() -> !gapsOnly.get())
        .build()
    );

    private final Setting<Boolean> combatLullOnly = sgGeneral.add(new BoolSetting.Builder()
        .name("combat-eat")
        .description("While KillAuraPlus is active with a target, only start eating on a lull (no pressing target) or at critical health.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> eatInFlight = sgGeneral.add(new BoolSetting.Builder()
        .name("eat-in-flight")
        .description("Allow eating while gliding on an elytra. Off, eating only happens on the ground or during regear survival.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> flightMinSpeed = sgGeneral.add(new DoubleSetting.Builder()
        .name("flight-min-speed")
        .description("Minimum horizontal speed, in blocks per tick, required to start eating while gliding.")
        .defaultValue(1.2)
        .min(0.0)
        .sliderRange(0.0, 3.0)
        .build()
    );

    private final Setting<Double> flightReleaseSpeed = sgGeneral.add(new DoubleSetting.Builder()
        .name("flight-release-speed")
        .description("Horizontal speed, in blocks per tick, below which eating is released while gliding, such as a rocket kicking in.")
        .defaultValue(1.0)
        .min(0.0)
        .sliderRange(0.0, 3.0)
        .build()
    );

    private final Setting<Boolean> eatInRegearSurvival = sgGeneral.add(new BoolSetting.Builder()
        .name("eat-in-regear-survival")
        .description("Allow eating during AutoFlyingRegear when health drops to or below health-threshold. Off, AutoFlyingRegear always fully stands this module down.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> debug = sgGeneral.add(new BoolSetting.Builder()
        .name("debug")
        .description("Log start, finish and abort events for this module to chat.")
        .defaultValue(false)
        .build()
    );

    private static final int MAX_MEAL_TICKS = 60;
    private static final int MAX_HOLD_TICKS = 40;
    private static final int FALLBACK_USE_TIME = 30;
    private static final int EMERGENCY_FINISHED_COOLDOWN_TICKS = 80;

    private boolean eating;
    private int eatSlot = -1;
    private int prevSlot = -1;
    private int eatTicks;
    private int mealUseTime;
    private int biteStartTick;
    private int tickCounter;
    private int lastWantEatLogTick = -1000;
    private boolean wasUsingItem;
    private boolean restartSent;
    private int handRetryAfterTick;
    private int noBiteRetryAfterTick;
    private boolean emergencyMeal;
    private int emergencyFinishedCooldownUntilTick;
    private float healthMark;
    private int healthMarkTick;
    private boolean fireworksHeld;
    private int fireworksHeldSinceTick;
    private boolean fireworksHoldExpired;
    private boolean holdUnavailable;

    public AutoEatSync() {
        super(HunterBuddyAddon.UTILITY_CATEGORY, "auto-eat-sync", "Eats gap apples without pausing Baritone or the fly, dodging AutoFlyingRegear, rocket windows and KillAuraPlus swings, except at emergency health, where it eats first and Baritone waits.");
    }

    @Override
    public void onActivate() {
        eating = false;
        eatSlot = -1;
        prevSlot = -1;
        eatTicks = 0;
        mealUseTime = 0;
        biteStartTick = 0;
        tickCounter = 0;
        lastWantEatLogTick = -1000;
        handRetryAfterTick = 0;
        noBiteRetryAfterTick = 0;
        emergencyMeal = false;
        emergencyFinishedCooldownUntilTick = 0;
        healthMark = 0.0f;
        healthMarkTick = 0;
        fireworksHeldSinceTick = 0;
        fireworksHoldExpired = false;
    }

    @Override
    public void onDeactivate() {
        if (eating) stopEating("disabled");
        holdBaritoneFireworks(false);
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        tickCounter++;

        if (fireworksHeld && tickCounter - fireworksHeldSinceTick >= MAX_HOLD_TICKS) {
            fireworksHoldExpired = true;
            holdBaritoneFireworks(false);
        }

        if (mc.player == null || mc.world == null || mc.interactionManager == null || !mc.player.isAlive()) {
            if (eating) stopEating("disabled");
            return;
        }

        float health = mc.player.getHealth();
        if (health > healthMark || tickCounter - healthMarkTick > 40) {
            healthMark = health;
            healthMarkTick = tickCounter;
        }

        if (regearRunning()) {
            boolean healthCritical = (eatInRegearSurvival.get() && mc.player.getHealth() <= healthThreshold.get()) || emergency() || emergencyMeal;
            if (!healthCritical) {
                if (eating) stopEating("regear");
                return;
            }
        }

        if (eating) {
            if (eatSlot != SlotUtils.OFFHAND && mc.player.getInventory().getSelectedSlot() != eatSlot) {
                prevSlot = -1;
                stopEating("hand-taken");
                handRetryAfterTick = tickCounter + 60;
                return;
            }

            if (!emergencyMeal && emergency()) {
                emergencyMeal = true;
                holdBaritoneFireworks(emergencyHoldWanted());
            }

            if (!shouldEat()) {
                stopEating("satisfied");
                return;
            }

            eatTicks++;

            if (eatTicks > Math.max(MAX_MEAL_TICKS, 2 * mealUseTime + 5)) {
                stopEating("meal-timeout");
                noBiteRetryAfterTick = tickCounter + 60;
                return;
            }

            if (!wasUsingItem && tickCounter - biteStartTick >= 20) {
                stopEating("no-bite");
                noBiteRetryAfterTick = tickCounter + 60;
                return;
            }

            if (mustStop()) {
                stopEating(mustStopReason());
                return;
            }

            if (!isEdible(stackAt(eatSlot))) {
                int newSlot = findSlot();
                if (newSlot == -1) {
                    stopEating("disabled");
                    return;
                }
                if (waitingForQuiet(newSlot)) return;
                if (!changeSlot(newSlot)) {
                    stopEating("disabled");
                    return;
                }
                mealUseTime = useTimeOf(stackAt(eatSlot));
            }

            if (emergencyMeal) holdBaritoneFireworks(emergencyHoldWanted());
            continueEating();
            return;
        }

        if (emergencyMeal && !emergency()) {
            emergencyMeal = false;
            holdBaritoneFireworks(false);
        }

        if (mc.player.isUsingItem() && mc.player.getStackInHand(mc.player.getActiveHand()).get(DataComponentTypes.FOOD) != null) return;

        boolean wantsToEat = shouldEat();
        if (wantsToEat && safeToStart() && (emergency() || (tickCounter >= noBiteRetryAfterTick && tickCounter >= handRetryAfterTick))) {
            int slot = findSlot();
            if (slot != -1) beginEating(slot);
        } else if (wantsToEat && debug.get()) {
            logWantsToEat();
        }
    }

    public boolean isEating() {
        return eating;
    }

    private boolean regearRunning() {
        AutoFlyingRegear regear = Modules.get().get(AutoFlyingRegear.class);
        return regear != null && regear.isRunning();
    }

    private boolean shouldEat() {
        boolean hungerLow = mc.player.getHungerManager().getFoodLevel() <= hungerThreshold.get();
        boolean healthLow = mc.player.getHealth() <= healthThreshold.get() || emergency() || emergencyMeal;
        if (!hungerLow && !healthLow) return false;

        return findSlot() != -1;
    }

    private boolean emergency() {
        float health = mc.player.getHealth();
        if (health <= emergencyHealth.get()) return true;
        if (tickCounter < emergencyFinishedCooldownUntilTick) return false;
        return healthMark - health >= emergencyDrop.get();
    }

    private boolean mustStop() {
        if (emergency() || emergencyMeal) return false;
        return elytraMustStop() || combatMustStop();
    }

    private boolean bouncing() {
        ElytraBounce bounce = Modules.get().get(ElytraBounce.class);
        return bounce != null && bounce.isBouncing();
    }

    private boolean elytraMustStop() {
        boolean bouncing = bouncing();
        if (!mc.player.isGliding() && !bouncing) return false;
        if (!eatInFlight.get()) return true;
        if (bouncing) return mc.player.horizontalCollision;

        Vec3d velocity = mc.player.getVelocity();
        double hSpeed = Math.hypot(velocity.x, velocity.z);
        return hSpeed < flightReleaseSpeed.get() || mc.player.horizontalCollision || mc.player.verticalCollision;
    }

    private boolean combatMustStop() {
        KillAuraPlus killAura = Modules.get().get(KillAuraPlus.class);
        return killAura != null && killAura.isAboutToAttack();
    }

    private String mustStopReason() {
        boolean bouncing = bouncing();
        if (mc.player.isGliding() || bouncing) {
            if (!eatInFlight.get()) return "disabled";

            Vec3d velocity = mc.player.getVelocity();
            double hSpeed = Math.hypot(velocity.x, velocity.z);
            if (!bouncing && hSpeed < flightReleaseSpeed.get()) return "rocket-window";
            if (mc.player.horizontalCollision || (!bouncing && mc.player.verticalCollision)) return "collision";
        }

        KillAuraPlus killAura = Modules.get().get(KillAuraPlus.class);
        if (killAura != null && killAura.isAboutToAttack()) return "target-in-range";

        return "disabled";
    }

    private String currentContext() {
        if (regearRunning()) return "regear-survival";
        if (bouncing()) return "bounce";
        if (mc.player.isGliding()) return "flight";

        KillAuraPlus killAura = Modules.get().get(KillAuraPlus.class);
        if (killAura != null && killAura.isActive() && killAura.hasActiveTarget()) return "combat";

        return "ground";
    }

    private void logWantsToEat() {
        if (tickCounter - lastWantEatLogTick < 40) return;
        lastWantEatLogTick = tickCounter;
        info("[AutoEatSync] wants to eat but waiting for a safe window");
    }

    private boolean safeToStart() {
        if (emergency()) return true;

        boolean bouncing = bouncing();
        if (mc.player.isGliding() || bouncing) {
            if (!eatInFlight.get()) return false;

            Vec3d velocity = mc.player.getVelocity();
            double hSpeed = Math.hypot(velocity.x, velocity.z);
            if (mc.player.horizontalCollision || (!bouncing && (hSpeed < flightMinSpeed.get() || mc.player.verticalCollision))) return false;
        }

        KillAuraPlus killAura = Modules.get().get(KillAuraPlus.class);
        if (killAura != null && killAura.isActive()) {
            if (killAura.isAboutToAttack()) return false;

            if (combatLullOnly.get()) {
                boolean healthCritical = mc.player.getHealth() <= healthThreshold.get();
                if (killAura.hasActiveTarget() && !healthCritical) return false;
            }
        }

        return true;
    }

    private ItemStack stackAt(int slot) {
        if (slot == SlotUtils.OFFHAND) return mc.player.getOffHandStack();
        return mc.player.getInventory().getStack(slot);
    }

    private boolean isEdible(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;

        if (gapsOnly.get()) {
            Item item = stack.getItem();
            return item == Items.GOLDEN_APPLE || item == Items.ENCHANTED_GOLDEN_APPLE;
        }

        if (stack.get(DataComponentTypes.FOOD) == null) return false;
        if (respectAutoEatBlacklist.get()) {
            AutoEat autoEat = Modules.get().get(AutoEat.class);
            if (autoEat != null && autoEat.blacklist.get().contains(stack.getItem())) return false;
        }
        return true;
    }

    private int findSlot() {
        if (emergency() || emergencyMeal) {
            int gapSlot = findEnchantedGap();
            if (gapSlot != -1) return gapSlot;
        }

        if (isEdible(mc.player.getOffHandStack())) return SlotUtils.OFFHAND;

        int slot = findInRange(SlotUtils.HOTBAR_START, SlotUtils.HOTBAR_END);
        if (slot != -1) return slot;

        return findInRange(SlotUtils.MAIN_START, SlotUtils.MAIN_END);
    }

    private int findInRange(int start, int end) {
        for (int i = start; i <= end; i++) {
            if (isEdible(mc.player.getInventory().getStack(i))) return i;
        }

        return -1;
    }

    private int findEnchantedGap() {
        if (mc.player.getOffHandStack().getItem() == Items.ENCHANTED_GOLDEN_APPLE) return SlotUtils.OFFHAND;

        for (int i = SlotUtils.HOTBAR_START; i <= SlotUtils.HOTBAR_END; i++) {
            if (mc.player.getInventory().getStack(i).getItem() == Items.ENCHANTED_GOLDEN_APPLE) return i;
        }

        for (int i = SlotUtils.MAIN_START; i <= SlotUtils.MAIN_END; i++) {
            if (mc.player.getInventory().getStack(i).getItem() == Items.ENCHANTED_GOLDEN_APPLE) return i;
        }

        return -1;
    }

    private boolean emergencyHoldWanted() {
        return !mc.player.isInLava() || stackAt(eatSlot).getItem() == Items.ENCHANTED_GOLDEN_APPLE;
    }

    private boolean changeSlot(int slot) {
        if (slot == SlotUtils.OFFHAND) {
            eatSlot = SlotUtils.OFFHAND;
            return true;
        }

        if (SlotUtils.isHotbar(slot)) {
            InvUtils.swap(slot, false);
            eatSlot = slot;
            return true;
        }

        // Straight into the chosen hotbar slot, whatever is already there: the
        // move is an exchange, so the occupant lands in the inventory where the
        // food came from and comes back the same way afterwards. Demanding an
        // empty slot meant a full hotbar left a whole stack of gaps unreachable
        // in the inventory and nothing was ever eaten.
        int target = SlotUtils.HOTBAR_START + fetchSlot.get() - 1;
        InvUtils.move().from(slot).toHotbar(fetchSlot.get() - 1);
        InvUtils.swap(target, false);
        eatSlot = target;
        return true;
    }

    private boolean waitingForQuiet(int slot) {
        return slot != SlotUtils.OFFHAND && !SlotUtils.isHotbar(slot) && !QuietClicks.readyOrSettle();
    }

    private void beginEating(int slot) {
        if (waitingForQuiet(slot)) return;
        ElytraBounce bounce = Modules.get().get(ElytraBounce.class);
        if (bounce != null && !bounce.prepareForEating()) return;

        if (prevSlot == -1) prevSlot = mc.player.getInventory().getSelectedSlot();
        if (!changeSlot(slot)) return;

        mc.options.useKey.setPressed(true);
        if (!mc.player.isUsingItem()) useFood();

        eating = true;
        eatTicks = 0;
        mealUseTime = useTimeOf(stackAt(eatSlot));
        biteStartTick = tickCounter;
        wasUsingItem = false;
        restartSent = false;
        emergencyMeal = emergency();
        fireworksHoldExpired = false;
        if (emergencyMeal) holdBaritoneFireworks(emergencyHoldWanted());

        if (debug.get()) {
            Vec3d velocity = mc.player.getVelocity();
            double hSpeed = Math.hypot(velocity.x, velocity.z);
            info("[AutoEatSync] eating " + stackAt(eatSlot).getItem().getName().getString() + " — context " + currentContext()
                + (emergencyMeal ? (fireworksHeld ? ", emergency, baritone rockets held" : ", emergency") : "")
                + ", hunger " + mc.player.getHungerManager().getFoodLevel() + ", health " + mc.player.getHealth()
                + ", speed " + String.format("%.2f", hSpeed) + " b/t");
        }
    }

    private void useFood() {
        mc.interactionManager.interactItem(mc.player, eatSlot == SlotUtils.OFFHAND ? Hand.OFF_HAND : Hand.MAIN_HAND);
    }

    private void continueEating() {
        mc.options.useKey.setPressed(true);

        if (mc.player.isUsingItem()) {
            wasUsingItem = true;
            return;
        }

        if (wasUsingItem) {
            if (tickCounter - biteStartTick >= mealUseTime) {
                if (debug.get()) info("[AutoEatSync] finished after " + eatTicks + " ticks");
                stopEating("finished");
                return;
            }

            wasUsingItem = false;
            restartSent = false;
            biteStartTick = tickCounter;
            useFood();
            if (debug.get()) info("[AutoEatSync] bite cut after " + eatTicks + " of " + mealUseTime + " ticks — biting again");
            return;
        }

        if (eatTicks > 10 && !restartSent) {
            useFood();
            restartSent = true;
        }
    }

    private int useTimeOf(ItemStack stack) {
        int useTime = stack.getMaxUseTime(mc.player);
        return useTime > 0 ? useTime : FALLBACK_USE_TIME;
    }

    private boolean isInterruption(String reason) {
        return switch (reason) {
            case "finished", "satisfied", "disabled", "regear" -> false;
            default -> true;
        };
    }

    private void stopEating(String reason) {
        if (debug.get()) info("[AutoEatSync] aborted after " + eatTicks + " ticks — reason " + reason);

        if ("finished".equals(reason) && emergencyMeal && mc.player != null
                && mc.player.getHealth() > emergencyHealth.get()) {
            emergencyFinishedCooldownUntilTick = tickCounter + EMERGENCY_FINISHED_COOLDOWN_TICKS;
            healthMark = mc.player.getHealth();
            healthMarkTick = tickCounter;
        }

        if (!(mc.player != null && emergency() && isInterruption(reason))) {
            emergencyMeal = false;
            holdBaritoneFireworks(false);

            if (mc.player != null && eatSlot != SlotUtils.OFFHAND && prevSlot != -1) changeSlot(prevSlot);

            prevSlot = -1;
        }

        mc.options.useKey.setPressed(false);
        eating = false;
        eatSlot = -1;
        eatTicks = 0;
    }

    private void holdBaritoneFireworks(boolean hold) {
        if (hold && fireworksHoldExpired) return;
        if (hold == fireworksHeld || holdUnavailable) return;
        try {
            Object settings = baritone.api.BaritoneAPI.getSettings();
            Object setting = settings.getClass().getField("elytraHoldFireworks").get(settings);
            setting.getClass().getField("value").set(setting, hold);
            fireworksHeld = hold;
            if (hold) fireworksHeldSinceTick = tickCounter;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            holdUnavailable = true;
            info("[AutoEatSync] baritone has no elytraHoldFireworks setting - its rockets can still take the hand during an emergency meal");
        }
    }
}
