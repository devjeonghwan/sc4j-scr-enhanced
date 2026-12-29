package org.fogofwarlabs.sc4j.screnhanced.script.core;

import org.fogofwarlabs.sc4j.scr.data.format.dat.FlingyDat;
import org.fogofwarlabs.sc4j.scr.data.format.dat.ImagesDat;
import org.fogofwarlabs.sc4j.scr.data.format.dat.OrdersDat;
import org.fogofwarlabs.sc4j.scr.data.format.dat.SpritesDat;
import org.fogofwarlabs.sc4j.scr.data.format.dat.TechdataDat;
import org.fogofwarlabs.sc4j.scr.data.format.dat.UnitsDat;
import org.fogofwarlabs.sc4j.scr.data.format.dat.UpgradesDat;
import org.fogofwarlabs.sc4j.scr.data.format.dat.WeaponsDat;
import org.fogofwarlabs.sc4j.scr.data.type.constant.UnitAvailabilityFlags;
import org.fogofwarlabs.sc4j.scr.data.type.constant.UnitComputerFlags;
import org.fogofwarlabs.sc4j.scr.data.type.constant.UnitGroupFlags;
import org.fogofwarlabs.sc4j.scr.data.type.constant.UnitTypeFlags;
import org.fogofwarlabs.sc4j.scr.data.type.constant.WeaponTargetFlags;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

import static java.util.Map.entry;

/**
 * Names the constants of the SC:R table definitions that the columns and flags of {@link ScriptDatTables} are named after.
 */
final class ScriptDatNames {
    /**
     * The names of the constants of {@link UnitsDat} by field name.
     */
    static final @NotNull Map<@NotNull String, @NotNull String> UNITS_DAT = Map.ofEntries(
            entry(UnitsDat.FLINGY_TYPE, "FLINGY_TYPE"),
            entry(UnitsDat.FIRST_SUBUNIT, "FIRST_SUBUNIT"),
            entry(UnitsDat.SECOND_SUBUNIT, "SECOND_SUBUNIT"),
            entry(UnitsDat.INFESTED_TYPE, "INFESTED_TYPE"),
            entry(UnitsDat.CONSTRUCTION_IMAGE, "CONSTRUCTION_IMAGE"),
            entry(UnitsDat.INITIAL_DIRECTION, "INITIAL_DIRECTION"),
            entry(UnitsDat.SHIELD_ENABLED, "SHIELD_ENABLED"),
            entry(UnitsDat.SHIELD_AMOUNT, "SHIELD_AMOUNT"),
            entry(UnitsDat.HIT_POINTS, "HIT_POINTS"),
            entry(UnitsDat.ELEVATION_LEVEL, "ELEVATION_LEVEL"),
            entry(UnitsDat.UNKNOWN_BYTE, "UNKNOWN_BYTE"),
            entry(UnitsDat.SUBLABEL, "SUBLABEL"),
            entry(UnitsDat.COMPUTER_IDLE_ORDER, "COMPUTER_IDLE_ORDER"),
            entry(UnitsDat.HUMAN_IDLE_ORDER, "HUMAN_IDLE_ORDER"),
            entry(UnitsDat.RETURN_TO_IDLE_ORDER, "RETURN_TO_IDLE_ORDER"),
            entry(UnitsDat.ATTACK_UNIT_ORDER, "ATTACK_UNIT_ORDER"),
            entry(UnitsDat.ATTACK_MOVE_ORDER, "ATTACK_MOVE_ORDER"),
            entry(UnitsDat.GROUND_WEAPON, "GROUND_WEAPON"),
            entry(UnitsDat.MAXIMUM_GROUND_HITS, "MAXIMUM_GROUND_HITS"),
            entry(UnitsDat.AIR_WEAPON, "AIR_WEAPON"),
            entry(UnitsDat.MAXIMUM_AIR_HITS, "MAXIMUM_AIR_HITS"),
            entry(UnitsDat.COMPUTER_INTERNAL_FLAGS, "COMPUTER_INTERNAL_FLAGS"),
            entry(UnitsDat.FLAGS, "FLAGS"),
            entry(UnitsDat.TARGET_ACQUISITION_RANGE, "TARGET_ACQUISITION_RANGE"),
            entry(UnitsDat.SIGHT_RANGE, "SIGHT_RANGE"),
            entry(UnitsDat.ARMOR_UPGRADE, "ARMOR_UPGRADE"),
            entry(UnitsDat.SIZE_CLASS, "SIZE_CLASS"),
            entry(UnitsDat.ARMOR, "ARMOR"),
            entry(UnitsDat.RIGHT_CLICK_ACTION, "RIGHT_CLICK_ACTION"),
            entry(UnitsDat.READY_SOUND, "READY_SOUND"),
            entry(UnitsDat.WHAT_SOUND_START, "WHAT_SOUND_START"),
            entry(UnitsDat.WHAT_SOUND_END, "WHAT_SOUND_END"),
            entry(UnitsDat.ANNOYED_SOUND_START, "ANNOYED_SOUND_START"),
            entry(UnitsDat.ANNOYED_SOUND_END, "ANNOYED_SOUND_END"),
            entry(UnitsDat.YES_SOUND_START, "YES_SOUND_START"),
            entry(UnitsDat.YES_SOUND_END, "YES_SOUND_END"),
            entry(UnitsDat.PLACEMENT_WIDTH, "PLACEMENT_WIDTH"),
            entry(UnitsDat.PLACEMENT_HEIGHT, "PLACEMENT_HEIGHT"),
            entry(UnitsDat.ADDON_HORIZONTAL_OFFSET, "ADDON_HORIZONTAL_OFFSET"),
            entry(UnitsDat.ADDON_VERTICAL_OFFSET, "ADDON_VERTICAL_OFFSET"),
            entry(UnitsDat.DIMENSION_LEFT, "DIMENSION_LEFT"),
            entry(UnitsDat.DIMENSION_UP, "DIMENSION_UP"),
            entry(UnitsDat.DIMENSION_RIGHT, "DIMENSION_RIGHT"),
            entry(UnitsDat.DIMENSION_DOWN, "DIMENSION_DOWN"),
            entry(UnitsDat.PORTRAIT, "PORTRAIT"),
            entry(UnitsDat.MINERAL_COST, "MINERAL_COST"),
            entry(UnitsDat.GAS_COST, "GAS_COST"),
            entry(UnitsDat.BUILD_TIME, "BUILD_TIME"),
            entry(UnitsDat.REQUIREMENT_INDEX, "REQUIREMENT_INDEX"),
            entry(UnitsDat.GROUP_FLAGS, "GROUP_FLAGS"),
            entry(UnitsDat.SUPPLY_PROVIDED, "SUPPLY_PROVIDED"),
            entry(UnitsDat.SUPPLY_REQUIRED, "SUPPLY_REQUIRED"),
            entry(UnitsDat.SPACE_REQUIRED, "SPACE_REQUIRED"),
            entry(UnitsDat.SPACE_PROVIDED, "SPACE_PROVIDED"),
            entry(UnitsDat.BUILD_SCORE, "BUILD_SCORE"),
            entry(UnitsDat.DESTROY_SCORE, "DESTROY_SCORE"),
            entry(UnitsDat.MAP_STRING_INDEX, "MAP_STRING_INDEX"),
            entry(UnitsDat.BROOD_WAR_FLAG, "BROOD_WAR_FLAG"),
            entry(UnitsDat.AVAILABILITY_FLAGS, "AVAILABILITY_FLAGS")
    );

    /**
     * The names of the constants of {@link WeaponsDat} by field name.
     */
    static final @NotNull Map<@NotNull String, @NotNull String> WEAPONS_DAT = Map.ofEntries(
            entry(WeaponsDat.LABEL, "LABEL"),
            entry(WeaponsDat.FLINGY_TYPE, "FLINGY_TYPE"),
            entry(WeaponsDat.SPECIAL_ATTACK, "SPECIAL_ATTACK"),
            entry(WeaponsDat.TARGET_FLAGS, "TARGET_FLAGS"),
            entry(WeaponsDat.MINIMUM_RANGE, "MINIMUM_RANGE"),
            entry(WeaponsDat.MAXIMUM_RANGE, "MAXIMUM_RANGE"),
            entry(WeaponsDat.DAMAGE_UPGRADE, "DAMAGE_UPGRADE"),
            entry(WeaponsDat.DAMAGE_TYPE, "DAMAGE_TYPE"),
            entry(WeaponsDat.BEHAVIOR, "BEHAVIOR"),
            entry(WeaponsDat.LIFETIME, "LIFETIME"),
            entry(WeaponsDat.EXPLOSION_TYPE, "EXPLOSION_TYPE"),
            entry(WeaponsDat.INNER_SPLASH_RADIUS, "INNER_SPLASH_RADIUS"),
            entry(WeaponsDat.MEDIUM_SPLASH_RADIUS, "MEDIUM_SPLASH_RADIUS"),
            entry(WeaponsDat.OUTER_SPLASH_RADIUS, "OUTER_SPLASH_RADIUS"),
            entry(WeaponsDat.DAMAGE_AMOUNT, "DAMAGE_AMOUNT"),
            entry(WeaponsDat.DAMAGE_BONUS, "DAMAGE_BONUS"),
            entry(WeaponsDat.COOLDOWN, "COOLDOWN"),
            entry(WeaponsDat.DAMAGE_FACTOR, "DAMAGE_FACTOR"),
            entry(WeaponsDat.ATTACK_ANGLE, "ATTACK_ANGLE"),
            entry(WeaponsDat.LAUNCH_SPIN, "LAUNCH_SPIN"),
            entry(WeaponsDat.FORWARD_OFFSET, "FORWARD_OFFSET"),
            entry(WeaponsDat.UPWARD_OFFSET, "UPWARD_OFFSET"),
            entry(WeaponsDat.TARGET_ERROR_MESSAGE, "TARGET_ERROR_MESSAGE"),
            entry(WeaponsDat.ICON, "ICON")
    );

    /**
     * The names of the constants of {@link FlingyDat} by field name.
     */
    static final @NotNull Map<@NotNull String, @NotNull String> FLINGY_DAT = Map.ofEntries(
            entry(FlingyDat.SPRITE, "SPRITE"),
            entry(FlingyDat.TOP_SPEED, "TOP_SPEED"),
            entry(FlingyDat.ACCELERATION, "ACCELERATION"),
            entry(FlingyDat.HALT_DISTANCE, "HALT_DISTANCE"),
            entry(FlingyDat.TURN_RATE, "TURN_RATE"),
            entry(FlingyDat.UNUSED, "UNUSED"),
            entry(FlingyDat.MOVEMENT_CONTROL, "MOVEMENT_CONTROL")
    );

    /**
     * The names of the constants of {@link SpritesDat} by field name.
     */
    static final @NotNull Map<@NotNull String, @NotNull String> SPRITES_DAT = Map.ofEntries(
            entry(SpritesDat.IMAGE, "IMAGE"),
            entry(SpritesDat.HEALTH_BAR_WIDTH, "HEALTH_BAR_WIDTH"),
            entry(SpritesDat.UNUSED, "UNUSED"),
            entry(SpritesDat.VISIBLE, "VISIBLE"),
            entry(SpritesDat.SELECTION_CIRCLE, "SELECTION_CIRCLE"),
            entry(SpritesDat.SELECTION_CIRCLE_OFFSET, "SELECTION_CIRCLE_OFFSET")
    );

    /**
     * The names of the constants of {@link ImagesDat} by field name.
     */
    static final @NotNull Map<@NotNull String, @NotNull String> IMAGES_DAT = Map.ofEntries(
            entry(ImagesDat.GRAPHICS_FILE, "GRAPHICS_FILE"),
            entry(ImagesDat.GRAPHIC_TURNS, "GRAPHIC_TURNS"),
            entry(ImagesDat.CLICKABLE, "CLICKABLE"),
            entry(ImagesDat.FULL_ISCRIPT, "FULL_ISCRIPT"),
            entry(ImagesDat.DRAW_IF_CLOAKED, "DRAW_IF_CLOAKED"),
            entry(ImagesDat.DRAW_FUNCTION, "DRAW_FUNCTION"),
            entry(ImagesDat.COLOR_SHIFT, "COLOR_SHIFT"),
            entry(ImagesDat.ISCRIPT, "ISCRIPT"),
            entry(ImagesDat.SHIELD_OVERLAY, "SHIELD_OVERLAY"),
            entry(ImagesDat.ATTACK_OVERLAY, "ATTACK_OVERLAY"),
            entry(ImagesDat.DAMAGE_OVERLAY, "DAMAGE_OVERLAY"),
            entry(ImagesDat.SPECIAL_OVERLAY, "SPECIAL_OVERLAY"),
            entry(ImagesDat.LANDING_DUST_OVERLAY, "LANDING_DUST_OVERLAY"),
            entry(ImagesDat.LIFTOFF_DUST_OVERLAY, "LIFTOFF_DUST_OVERLAY")
    );

    /**
     * The names of the constants of {@link UpgradesDat} by field name.
     */
    static final @NotNull Map<@NotNull String, @NotNull String> UPGRADES_DAT = Map.ofEntries(
            entry(UpgradesDat.MINERAL_COST, "MINERAL_COST"),
            entry(UpgradesDat.MINERAL_COST_FACTOR, "MINERAL_COST_FACTOR"),
            entry(UpgradesDat.GAS_COST, "GAS_COST"),
            entry(UpgradesDat.GAS_COST_FACTOR, "GAS_COST_FACTOR"),
            entry(UpgradesDat.RESEARCH_TIME, "RESEARCH_TIME"),
            entry(UpgradesDat.RESEARCH_TIME_FACTOR, "RESEARCH_TIME_FACTOR"),
            entry(UpgradesDat.REQUIREMENT_INDEX, "REQUIREMENT_INDEX"),
            entry(UpgradesDat.ICON, "ICON"),
            entry(UpgradesDat.LABEL, "LABEL"),
            entry(UpgradesDat.RACE, "RACE"),
            entry(UpgradesDat.MAXIMUM_LEVEL, "MAXIMUM_LEVEL"),
            entry(UpgradesDat.BROOD_WAR_FLAG, "BROOD_WAR_FLAG")
    );

    /**
     * The names of the constants of {@link TechdataDat} by field name.
     */
    static final @NotNull Map<@NotNull String, @NotNull String> TECHDATA_DAT = Map.ofEntries(
            entry(TechdataDat.MINERAL_COST, "MINERAL_COST"),
            entry(TechdataDat.GAS_COST, "GAS_COST"),
            entry(TechdataDat.RESEARCH_TIME, "RESEARCH_TIME"),
            entry(TechdataDat.ENERGY_COST, "ENERGY_COST"),
            entry(TechdataDat.RESEARCH_REQUIREMENT_INDEX, "RESEARCH_REQUIREMENT_INDEX"),
            entry(TechdataDat.USE_REQUIREMENT_INDEX, "USE_REQUIREMENT_INDEX"),
            entry(TechdataDat.ICON, "ICON"),
            entry(TechdataDat.LABEL, "LABEL"),
            entry(TechdataDat.RACE, "RACE"),
            entry(TechdataDat.RESEARCHED_FLAG, "RESEARCHED_FLAG"),
            entry(TechdataDat.BROOD_WAR_FLAG, "BROOD_WAR_FLAG")
    );

    /**
     * The names of the constants of {@link OrdersDat} by field name.
     */
    static final @NotNull Map<@NotNull String, @NotNull String> ORDERS_DAT = Map.ofEntries(
            entry(OrdersDat.LABEL, "LABEL"),
            entry(OrdersDat.USE_WEAPON_TARGETING, "USE_WEAPON_TARGETING"),
            entry(OrdersDat.UNUSED1, "UNUSED1"),
            entry(OrdersDat.UNUSED2, "UNUSED2"),
            entry(OrdersDat.SUBUNIT_INHERITANCE, "SUBUNIT_INHERITANCE"),
            entry(OrdersDat.UNUSED3, "UNUSED3"),
            entry(OrdersDat.CAN_BE_INTERRUPTED, "CAN_BE_INTERRUPTED"),
            entry(OrdersDat.CAN_BE_LIFTED, "CAN_BE_LIFTED"),
            entry(OrdersDat.CAN_BE_QUEUED, "CAN_BE_QUEUED"),
            entry(OrdersDat.DISABLING_KEEPS_TARGET, "DISABLING_KEEPS_TARGET"),
            entry(OrdersDat.CAN_BE_OBSTRUCTED, "CAN_BE_OBSTRUCTED"),
            entry(OrdersDat.FLEEABLE, "FLEEABLE"),
            entry(OrdersDat.UNUSED4, "UNUSED4"),
            entry(OrdersDat.WEAPON, "WEAPON"),
            entry(OrdersDat.TECHNOLOGY, "TECHNOLOGY"),
            entry(OrdersDat.ANIMATION, "ANIMATION"),
            entry(OrdersDat.HIGHLIGHT, "HIGHLIGHT"),
            entry(OrdersDat.REQUIREMENT_INDEX, "REQUIREMENT_INDEX"),
            entry(OrdersDat.OBSCURED_ORDER, "OBSCURED_ORDER")
    );

    /**
     * The names of the constants of {@link UnitTypeFlags} with their bits; bits without an established meaning are left out.
     */
    static final @NotNull Map<@NotNull String, @NotNull Integer> UNIT_TYPE_FLAGS = Map.ofEntries(
            entry("BUILDING", UnitTypeFlags.BUILDING),
            entry("ADDON", UnitTypeFlags.ADDON),
            entry("FLYER", UnitTypeFlags.FLYER),
            entry("WORKER", UnitTypeFlags.WORKER),
            entry("SUBUNIT", UnitTypeFlags.SUBUNIT),
            entry("FLYING_BUILDING", UnitTypeFlags.FLYING_BUILDING),
            entry("HERO", UnitTypeFlags.HERO),
            entry("REGENERATES_HIT_POINTS", UnitTypeFlags.REGENERATES_HIT_POINTS),
            entry("CLOAKABLE", UnitTypeFlags.CLOAKABLE),
            entry("TWO_UNITS_IN_ONE_EGG", UnitTypeFlags.TWO_UNITS_IN_ONE_EGG),
            entry("POWERUP", UnitTypeFlags.POWERUP),
            entry("RESOURCE_DEPOT", UnitTypeFlags.RESOURCE_DEPOT),
            entry("RESOURCE_CONTAINER", UnitTypeFlags.RESOURCE_CONTAINER),
            entry("ROBOTIC", UnitTypeFlags.ROBOTIC),
            entry("DETECTOR", UnitTypeFlags.DETECTOR),
            entry("ORGANIC", UnitTypeFlags.ORGANIC),
            entry("REQUIRES_CREEP", UnitTypeFlags.REQUIRES_CREEP),
            entry("REQUIRES_PSIONIC_MATRIX", UnitTypeFlags.REQUIRES_PSIONIC_MATRIX),
            entry("BURROWABLE", UnitTypeFlags.BURROWABLE),
            entry("SPELLCASTER", UnitTypeFlags.SPELLCASTER),
            entry("PERMANENT_CLOAK", UnitTypeFlags.PERMANENT_CLOAK),
            entry("IGNORE_SUPPLY_CHECK", UnitTypeFlags.IGNORE_SUPPLY_CHECK),
            entry("MEDIUM_OVERLAYS", UnitTypeFlags.MEDIUM_OVERLAYS),
            entry("LARGE_OVERLAYS", UnitTypeFlags.LARGE_OVERLAYS),
            entry("CAN_MOVE", UnitTypeFlags.CAN_MOVE),
            entry("CAN_TURN", UnitTypeFlags.CAN_TURN),
            entry("INVINCIBLE", UnitTypeFlags.INVINCIBLE),
            entry("MECHANICAL", UnitTypeFlags.MECHANICAL)
    );

    /**
     * The names of the constants of {@link UnitComputerFlags} with their bits; bits without an established meaning are left out.
     */
    static final @NotNull Map<@NotNull String, @NotNull Integer> UNIT_COMPUTER_FLAGS = Map.ofEntries(
            entry("ATTACK_GROUP_IGNORED", UnitComputerFlags.ATTACK_GROUP_IGNORED),
            entry("TOWN_UNIT", UnitComputerFlags.TOWN_UNIT)
    );

    /**
     * The names of the constants of {@link UnitGroupFlags} with their bits; bits without an established meaning are left out.
     */
    static final @NotNull Map<@NotNull String, @NotNull Integer> UNIT_GROUP_FLAGS = Map.ofEntries(
            entry("ZERG", UnitGroupFlags.ZERG),
            entry("TERRAN", UnitGroupFlags.TERRAN),
            entry("PROTOSS", UnitGroupFlags.PROTOSS),
            entry("MEN", UnitGroupFlags.MEN),
            entry("BUILDING", UnitGroupFlags.BUILDING),
            entry("FACTORY", UnitGroupFlags.FACTORY),
            entry("INDEPENDENT", UnitGroupFlags.INDEPENDENT),
            entry("NEUTRAL", UnitGroupFlags.NEUTRAL)
    );

    /**
     * The names of the constants of {@link UnitAvailabilityFlags} with their bits; bits without an established meaning are left out.
     */
    static final @NotNull Map<@NotNull String, @NotNull Integer> UNIT_AVAILABILITY_FLAGS = Map.ofEntries(
            entry("NON_NEUTRAL", UnitAvailabilityFlags.NON_NEUTRAL),
            entry("UNIT_LISTING", UnitAvailabilityFlags.UNIT_LISTING),
            entry("EXPANSION_ONLY", UnitAvailabilityFlags.EXPANSION_ONLY)
    );

    /**
     * The names of the constants of {@link WeaponTargetFlags} with their bits; bits without an established meaning are left out.
     */
    static final @NotNull Map<@NotNull String, @NotNull Integer> WEAPON_TARGET_FLAGS = Map.ofEntries(
            entry("AIR", WeaponTargetFlags.AIR),
            entry("GROUND", WeaponTargetFlags.GROUND),
            entry("MECHANICAL", WeaponTargetFlags.MECHANICAL),
            entry("ORGANIC", WeaponTargetFlags.ORGANIC),
            entry("NON_BUILDING", WeaponTargetFlags.NON_BUILDING),
            entry("NON_ROBOTIC", WeaponTargetFlags.NON_ROBOTIC),
            entry("TERRAIN", WeaponTargetFlags.TERRAIN),
            entry("ORGANIC_OR_MECHANICAL", WeaponTargetFlags.ORGANIC_OR_MECHANICAL),
            entry("OWN", WeaponTargetFlags.OWN)
    );


    private ScriptDatNames() {
    }
}
