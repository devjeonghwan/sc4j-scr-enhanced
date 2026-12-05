package org.fogofwarlabs.sc4j.screnhanced.script.core;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Holds the original data names of the SC:R types by id, which {@code getName(id)} of the {@code core} type namespaces returns and the
 * prelude names its type constants after ("Terran Marine" is {@code UnitType.TerranMarine}).
 */
final class ScriptTypeNames {
    /**
     * The names of the unit types, by {@code units.dat} entry.
     */
    static final @NotNull List<@NotNull String> UNIT_TYPES = List.of(
            "Terran Marine", "Terran Ghost", "Terran Vulture", "Terran Goliath", "Terran Goliath Turret", "Terran Siege Tank Tank Mode",
            "Terran Siege Tank Tank Mode Turret", "Terran SCV", "Terran Wraith", "Terran Science Vessel", "Hero Gui Montag", "Terran Dropship",
            "Terran Battlecruiser", "Terran Vulture Spider Mine", "Terran Nuclear Missile", "Terran Civilian", "Hero Sarah Kerrigan",
            "Hero Alan Schezar", "Hero Alan Schezar Turret", "Hero Jim Raynor Vulture", "Hero Jim Raynor Marine", "Hero Tom Kazansky",
            "Hero Magellan", "Hero Edmund Duke Tank Mode", "Hero Edmund Duke Tank Mode Turret", "Hero Edmund Duke Siege Mode",
            "Hero Edmund Duke Siege Mode Turret", "Hero Arcturus Mengsk", "Hero Hyperion", "Hero Norad II", "Terran Siege Tank Siege Mode",
            "Terran Siege Tank Siege Mode Turret", "Terran Firebat", "Spell Scanner Sweep", "Terran Medic", "Zerg Larva", "Zerg Egg", "Zerg Zergling",
            "Zerg Hydralisk", "Zerg Ultralisk", "Zerg Broodling", "Zerg Drone", "Zerg Overlord", "Zerg Mutalisk", "Zerg Guardian", "Zerg Queen",
            "Zerg Defiler", "Zerg Scourge", "Hero Torrasque", "Hero Matriarch", "Zerg Infested Terran", "Hero Infested Kerrigan", "Hero Unclean One",
            "Hero Hunter Killer", "Hero Devouring One", "Hero Kukulza Mutalisk", "Hero Kukulza Guardian", "Hero Yggdrasill", "Terran Valkyrie",
            "Zerg Cocoon", "Protoss Corsair", "Protoss Dark Templar", "Zerg Devourer", "Protoss Dark Archon", "Protoss Probe", "Protoss Zealot",
            "Protoss Dragoon", "Protoss High Templar", "Protoss Archon", "Protoss Shuttle", "Protoss Scout", "Protoss Arbiter", "Protoss Carrier",
            "Protoss Interceptor", "Hero Dark Templar", "Hero Zeratul", "Hero Tassadar Zeratul Archon", "Hero Fenix Zealot", "Hero Fenix Dragoon",
            "Hero Tassadar", "Hero Mojo", "Hero Warbringer", "Hero Gantrithor", "Protoss Reaver", "Protoss Observer", "Protoss Scarab",
            "Hero Danimoth", "Hero Aldaris", "Hero Artanis", "Critter Rhynadon", "Critter Bengalaas", "Special Cargo Ship",
            "Special Mercenary Gunship", "Critter Scantid", "Critter Kakaru", "Critter Ragnasaur", "Critter Ursadon", "Zerg Lurker Egg",
            "Hero Raszagal", "Hero Samir Duran", "Hero Alexei Stukov", "Special Map Revealer", "Hero Gerard DuGalle", "Zerg Lurker",
            "Hero Infested Duran", "Spell Disruption Web", "Terran Command Center", "Terran Comsat Station", "Terran Nuclear Silo",
            "Terran Supply Depot", "Terran Refinery", "Terran Barracks", "Terran Academy", "Terran Factory", "Terran Starport",
            "Terran Control Tower", "Terran Science Facility", "Terran Covert Ops", "Terran Physics Lab", "Unused Terran1", "Terran Machine Shop",
            "Unused Terran2", "Terran Engineering Bay", "Terran Armory", "Terran Missile Turret", "Terran Bunker", "Special Crashed Norad II",
            "Special Ion Cannon", "Powerup Uraj Crystal", "Powerup Khalis Crystal", "Zerg Infested Command Center", "Zerg Hatchery", "Zerg Lair",
            "Zerg Hive", "Zerg Nydus Canal", "Zerg Hydralisk Den", "Zerg Defiler Mound", "Zerg Greater Spire", "Zerg Queens Nest",
            "Zerg Evolution Chamber", "Zerg Ultralisk Cavern", "Zerg Spire", "Zerg Spawning Pool", "Zerg Creep Colony", "Zerg Spore Colony",
            "Unused Zerg1", "Zerg Sunken Colony", "Special Overmind With Shell", "Special Overmind", "Zerg Extractor", "Special Mature Chrysalis",
            "Special Cerebrate", "Special Cerebrate Daggoth", "Unused Zerg2", "Protoss Nexus", "Protoss Robotics Facility", "Protoss Pylon",
            "Protoss Assimilator", "Unused Protoss1", "Protoss Observatory", "Protoss Gateway", "Unused Protoss2", "Protoss Photon Cannon",
            "Protoss Citadel of Adun", "Protoss Cybernetics Core", "Protoss Templar Archives", "Protoss Forge", "Protoss Stargate",
            "Special Stasis Cell Prison", "Protoss Fleet Beacon", "Protoss Arbiter Tribunal", "Protoss Robotics Support Bay",
            "Protoss Shield Battery", "Special Khaydarin Crystal Form", "Special Protoss Temple", "Special XelNaga Temple", "Resource Mineral Field",
            "Resource Mineral Field Type 2", "Resource Mineral Field Type 3", "Unused Cave", "Unused Cave In", "Unused Cantina",
            "Unused Mining Platform", "Unused Independant Command Center", "Special Independant Starport", "Unused Independant Jump Gate",
            "Unused Ruins", "Unused Khaydarin Crystal Formation", "Resource Vespene Geyser", "Special Warp Gate", "Special Psi Disrupter",
            "Unused Zerg Marker", "Unused Terran Marker", "Unused Protoss Marker", "Special Zerg Beacon", "Special Terran Beacon",
            "Special Protoss Beacon", "Special Zerg Flag Beacon", "Special Terran Flag Beacon", "Special Protoss Flag Beacon",
            "Special Power Generator", "Special Overmind Cocoon", "Spell Dark Swarm", "Special Floor Missile Trap", "Special Floor Hatch",
            "Special Upper Level Door", "Special Right Upper Level Door", "Special Pit Door", "Special Right Pit Door", "Special Floor Gun Trap",
            "Special Wall Missile Trap", "Special Wall Flame Trap", "Special Right Wall Missile Trap", "Special Right Wall Flame Trap",
            "Special Start Location", "Powerup Flag", "Powerup Young Chrysalis", "Powerup Psi Emitter", "Powerup Data Disk",
            "Powerup Khaydarin Crystal", "Powerup Mineral Cluster Type 1", "Powerup Mineral Cluster Type 2", "Powerup Protoss Gas Orb Type 1",
            "Powerup Protoss Gas Orb Type 2", "Powerup Zerg Gas Sac Type 1", "Powerup Zerg Gas Sac Type 2", "Powerup Terran Gas Tank Type 1",
            "Powerup Terran Gas Tank Type 2"
    );
    /**
     * The names of the weapon types, by {@code weapons.dat} entry.
     */
    static final @NotNull List<@NotNull String> WEAPON_TYPES = List.of(
            "Gauss Rifle", "Gauss Rifle Jim Raynor", "C 10 Canister Rifle", "C 10 Canister Rifle Sarah Kerrigan", "Fragmentation Grenade",
            "Fragmentation Grenade Jim Raynor", "Spider Mines", "Twin Autocannons", "Hellfire Missile Pack", "Twin Autocannons Alan Schezar",
            "Hellfire Missile Pack Alan Schezar", "Arclite Cannon", "Arclite Cannon Edmund Duke", "Fusion Cutter", "unknown entry 14",
            "Gemini Missiles", "Burst Lasers", "Gemini Missiles Tom Kazansky", "Burst Lasers Tom Kazansky", "ATS Laser Battery", "ATA Laser Battery",
            "ATS Laser Battery Hero", "ATA Laser Battery Hero", "ATS Laser Battery Hyperion", "ATA Laser Battery Hyperion", "Flame Thrower",
            "Flame Thrower Gui Montag", "Arclite Shock Cannon", "Arclite Shock Cannon Edmund Duke", "Longbolt Missile", "Yamato Gun",
            "Nuclear Strike", "Lockdown", "EMP Shockwave", "Irradiate", "Claws", "Claws Devouring One", "Claws Infested Kerrigan", "Needle Spines",
            "Needle Spines Hunter Killer", "Kaiser Blades", "Kaiser Blades Torrasque", "Toxic Spores", "Spines", "unknown entry 44",
            "unknown entry 45", "Acid Spore", "Acid Spore Kukulza", "Glave Wurm", "Glave Wurm Kukulza", "unknown entry 50", "unknown entry 51",
            "Seeker Spores", "Subterranean Tentacle", "Suicide Infested Terran", "Suicide Scourge", "Parasite", "Spawn Broodlings", "Ensnare",
            "Dark Swarm", "Plague", "Consume", "Particle Beam", "unknown entry 63", "Psi Blades", "Psi Blades Fenix", "Phase Disruptor",
            "Phase Disruptor Fenix", "unknown entry 68", "Psi Assault", "Psionic Shockwave", "Psionic Shockwave TZ Archon", "unknown entry 72",
            "Dual Photon Blasters", "Anti Matter Missiles", "Dual Photon Blasters Mojo", "Anti Matter Missiles Mojo", "Phase Disruptor Cannon",
            "Phase Disruptor Cannon Danimoth", "Pulse Cannon", "STS Photon Cannon", "STA Photon Cannon", "Scarab", "Stasis Field", "Psionic Storm",
            "Warp Blades Zeratul", "Warp Blades Hero", "unknown entry 87", "unknown entry 88", "unknown entry 89", "unknown entry 90",
            "unknown entry 91", "Platform Laser Battery", "Independant Laser Battery", "unknown entry 94", "unknown entry 95",
            "Twin Autocannons Floor Trap", "Hellfire Missile Pack Wall Trap", "Flame Thrower Wall Trap", "Hellfire Missile Pack Floor Trap",
            "Neutron Flare", "Disruption Web", "Restoration", "Halo Rockets", "Corrosive Acid", "Mind Control", "Feedback", "Optical Flare",
            "Maelstrom", "Subterranean Spines", "Warp Blades", "C 10 Canister Rifle Samir Duran", "C 10 Canister Rifle Infested Duran",
            "Dual Photon Blasters Artanis", "Anti Matter Missiles Artanis", "C 10 Canister Rifle Alexei Stukov", "unknown entry 116",
            "unknown entry 117", "unknown entry 118", "unknown entry 119", "unknown entry 120", "unknown entry 121", "unknown entry 122",
            "unknown entry 123", "unknown entry 124", "unknown entry 125", "unknown entry 126", "unknown entry 127", "unknown entry 128",
            "unknown entry 129"
    );
    /**
     * The names of the upgrade types, by {@code upgrades.dat} entry.
     */
    static final @NotNull List<@NotNull String> UPGRADE_TYPES = List.of(
            "Terran Infantry Armor", "Terran Vehicle Plating", "Terran Ship Plating", "Zerg Carapace", "Zerg Flyer Carapace", "Protoss Ground Armor",
            "Protoss Air Armor", "Terran Infantry Weapons", "Terran Vehicle Weapons", "Terran Ship Weapons", "Zerg Melee Attacks",
            "Zerg Missile Attacks", "Zerg Flyer Attacks", "Protoss Ground Weapons", "Protoss Air Weapons", "Protoss Plasma Shields", "U 238 Shells",
            "Ion Thrusters", "unknown entry 18", "Titan Reactor", "Ocular Implants", "Moebius Reactor", "Apollo Reactor", "Colossus Reactor",
            "Ventral Sacs", "Antennae", "Pneumatized Carapace", "Metabolic Boost", "Adrenal Glands", "Muscular Augments", "Grooved Spines",
            "Gamete Meiosis", "Metasynaptic Node", "Singularity Charge", "Leg Enhancements", "Scarab Damage", "Reaver Capacity", "Gravitic Drive",
            "Sensor Array", "Gravitic Boosters", "Khaydarin Amulet", "Apial Sensors", "Gravitic Thrusters", "Carrier Capacity", "Khaydarin Core",
            "unknown entry 45", "unknown entry 46", "Argus Jewel", "unknown entry 48", "Argus Talisman", "unknown entry 50", "Caduceus Reactor",
            "Chitinous Plating", "Anabolic Synthesis", "Charon Boosters", "Unused 55", "Unused 56", "Unused 57", "Unused 58", "Unused 59", "Unused 60"
    );
    /**
     * The names of the tech types, by {@code techdata.dat} entry.
     */
    static final @NotNull List<@NotNull String> TECH_TYPES = List.of(
            "Stim Packs", "Lockdown", "EMP Shockwave", "Spider Mines", "Scanner Sweep", "Tank Siege Mode", "Defensive Matrix", "Irradiate",
            "Yamato Gun", "Cloaking Field", "Personnel Cloaking", "Burrowing", "Infestation", "Spawn Broodlings", "Dark Swarm", "Plague", "Consume",
            "Ensnare", "Parasite", "Psionic Storm", "Hallucination", "Recall", "Stasis Field", "Archon Warp", "Restoration", "Disruption Web",
            "Unused 26", "Mind Control", "Dark Archon Meld", "Feedback", "Optical Flare", "Maelstrom", "Lurker Aspect", "Unused 33", "Healing",
            "Unused 35", "Unused 36", "Unused 37", "Unused 38", "Unused 39", "Unused 40", "Unused 41", "Unused 42", "Unused 43"
    );
    /**
     * The names of the order types, by {@code orders.dat} entry.
     */
    static final @NotNull List<@NotNull String> ORDER_TYPES = List.of(
            "Die", "Stop", "Guard", "PlayerGuard", "TurretGuard", "BunkerGuard", "Move", "ReaverStop", "AttackDefault", "MoveToAttack", "AttackUnit",
            "AttackFixedRange", "AttackTile", "Hover", "AttackMove", "InfestedCommandCenter", "UnusedNothing", "UnusedPowerup", "TowerGuard",
            "TowerAttack", "SpiderMine", "StayInRange", "TurretAttack", "Nothing", "NothingWait", "DroneStartBuild", "DroneBuild", "CastInfestation",
            "MoveToInfest", "InfestingCommandCenter", "PlaceBuilding", "PlaceProtossBuilding", "CreateProtossBuilding", "ConstructingBuilding",
            "Repair", "MoveToRepair", "PlaceAddon", "BuildAddon", "Train", "RallyPointUnit", "RallyPointTile", "ZergBirth", "ZergUnitMorph",
            "ZergBuildingMorph", "IncompleteBuilding", "IncompleteMorphing", "BuildNydusExit", "EnterNydusCanal", "IncompleteWarping", "Follow",
            "Carrier", "ReaverCarrierMove", "CarrierStop", "CarrierAttack", "CarrierMoveToAttack", "CarrierIgnore2", "CarrierFight",
            "CarrierHoldPosition", "Reaver", "ReaverAttack", "ReaverMoveToAttack", "ReaverFight", "ReaverHoldPosition", "TrainFighter",
            "InterceptorAttack", "ScarabAttack", "RechargeShieldsUnit", "RechargeShieldsBattery", "ShieldBattery", "InterceptorReturn", "DroneLand",
            "BuildingLand", "BuildingLiftoff", "DroneLiftOff", "LiftingOff", "ResearchTech", "Upgrade", "Larva", "SpawningLarva", "Harvest1",
            "Harvest2", "MoveToGas", "WaitForGas", "HarvestGas", "ReturnGas", "MoveToMinerals", "WaitForMinerals", "MiningMinerals",
            "GatheringInterrupted", "GatherWaitInterrupted", "ReturnMinerals", "RechargeShieldsUnitRemoveOverlay", "EnterTransport", "PickupIdle",
            "PickupTransport", "PickupBunker", "Pickup4", "PowerupIdle", "Sieging", "Unsieging", "WatchTarget", "InitCreepGrowth", "SpreadCreep",
            "StoppingCreepGrowth", "GuardianAspect", "ArchonWarp", "CompletingArchonSummon", "HoldPosition", "QueenHoldPosition", "Cloak", "Decloak",
            "Unload", "MoveUnload", "FireYamatoGun", "MoveToFireYamatoGun", "CastLockdown", "Burrowing", "Burrowed", "Unburrowing", "CastDarkSwarm",
            "CastParasite", "CastSpawnBroodlings", "CastEMPShockwave", "NukeWait", "NukeTrain", "NukeLaunch", "NukePaint", "NukeUnit",
            "CastNuclearStrike", "NukeTrack", "InitializeArbiter", "CloakNearbyUnits", "PlaceMine", "RightClickAction", "SuicideUnit",
            "SuicideLocation", "SuicideHoldPosition", "CastRecall", "Teleport", "CastScannerSweep", "Scanner", "CastDefensiveMatrix",
            "CastPsionicStorm", "CastIrradiate", "CastPlague", "CastConsume", "CastEnsnare", "CastStasisField", "CastHallucination", "Hallucination2",
            "ResetCollision", "ResetHarvestCollision", "Patrol", "CTFCOPInit", "CTFCOPStarted", "CTFCOP2", "ComputerAI", "AtkMoveEP", "HarassMove",
            "AIPatrol", "GuardPost", "RescuePassive", "Neutral", "ComputerReturn", "InitializePsiProvider", "SelfDestructing", "Critter", "HiddenGun",
            "OpenDoor", "CloseDoor", "HideTrap", "RevealTrap", "EnableDoodad", "DisableDoodad", "WarpIn", "MedicIdle", "MedicHeal", "HealMove",
            "MedicHoldPosition", "MedicHealToIdle", "CastRestoration", "CastDisruptionWeb", "CastMindControl", "DarkArchonMeld", "CastFeedback",
            "CastOpticalFlare", "CastMaelstrom", "JunkYardDog", "Fatal"
    );


    private ScriptTypeNames() {
    }
}
