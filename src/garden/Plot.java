package garden;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * One tilled plot on the farm: the tree growing in it and its soil moisture.
 *
 * {@link #tick} runs the plant's biology: soil dries out (or is watered by rain and
 * by its sprinkler, which the {@link WateringSystem} switches), growth speed depends
 * on moisture, season and weather, and a finished tree is auto-harvested after a while.
 * Dry soil, cockroaches, parasites, wind, root rot and frost cost the tree health; at zero
 * it dies, and a dead tree has to be chopped down before the bed can be replanted.
 *
 * Each plant has its own needs: a daily water requirement and the parasites it is vulnerable
 * to. They start as its species' values, and the gardener can change them when planting by hand.
 */
public class Plot {

    /** Grid size of the plot's canvas, in character cells. */
    public static final int COLS = 22;
    public static final int ROWS = 18;
    /** The trunk starts in the middle of the soil bed; the rows below are the bed's front edge. */
    public static final int START_X = COLS / 2;
    public static final int START_Y = ROWS - 3;

    // automation tuning (units per simulated second)
    private static final double DRAIN_RATE = 3.0;
    private static final double SPRINKLER_RATE = 30.0;
    public static final double WILT_BELOW = 15.0;
    private static final double GROWTH_RATE = 4.0;     // glyphs per second at full moisture
    private static final double HARVEST_AFTER = 10.0;  // seconds a grown tree waits before auto-harvest
    private static final double MANUAL_WATER = 35.0;
    private static final double WILT_DAMAGE = 5.0;     // health lost per second in dry soil
    public static final double RECOVERY = 2.0;         // health regained per second once watered
    private static final double POLLINATION_RATE = 2.0; // extra glyphs per second while a bee visits
    private static final double WATERLOGGED = 95.0;    // rain on soil this wet rots some roots
    public static final int CHOPS_TO_FELL = 3;
    private static final double FIRE_DAMAGE = 7.0;      // health lost per second while burning
    private static final double FIRE_DRYING = 10.0;     // fire bakes the soil dry, which wakes the sprinklers
    private static final double SPRINKLER_DOUSE = 4.0;  // a running sprinkler burns the fire out this much faster
    private static final double RAIN_DOUSE = 6.0;       // and so does rain
    /** Above this bed temperature (°C, = 104°F) trees suffer heat stress. The GUI's climate never gets this hot. */
    public static final double HEAT_LIMIT = 40.0;
    /** Health a fresh parasite infestation eats per simulated second (30 a day if nobody treats it). */
    public static final double PARASITE_DAMAGE = 3.0;
    /** An infestation weaker than this is gone. */
    public static final double INFESTATION_CLEARED = 0.15;
    /** Limits of a plant's daily water requirement, in mm. */
    public static final int MIN_WATER = 1;
    public static final int MAX_WATER = 100;

    /** EMPTY: a dead tree was chopped down and the bed is waiting to be replanted. */
    public enum State { GROWING, WILTING, MATURE, DEAD, EMPTY }

    private final String name;
    private Species species = Species.JUNIPER;
    private long seed;
    private List<Glyph> glyphs = Collections.emptyList();

    private double grown;          // how many glyphs are revealed (fractional)
    private double moisture;       // 0..100
    private boolean sprinklerOn;
    private double matureTime;
    private double health = 100;   // 0..100; drops while wilting
    private boolean dead;
    private boolean empty;
    private int chops;
    private double plantedDay;
    private String lastDamage = "unknown causes";
    private boolean wasWilting;
    private double burning;        // simulated seconds of fire left; 0 = not on fire
    private boolean charred;       // the tree burned to death
    private double recoveryRate = RECOVERY;
    private boolean parasitesFed;   // a parasite fed since the last tick, so no healing this tick
    private int waterRequirement = Species.JUNIPER.waterRequirement;   // mm a day
    private List<String> parasites = Species.JUNIPER.getParasites();
    private String infestation;     // the parasite feeding on the plant now, or null
    private double infestationStrength;   // 1 = fresh, up to 2; sprays bring it down

    public Plot(String name, double moisture) {
        this.name = name;
        this.moisture = moisture;
    }

    /** Generates a fresh tree for this plot, with its species' usual needs. */
    public void plant(Species species, long seed, int baseLife, int baseMultiplier, double today) {
        plant(species, seed, baseLife, baseMultiplier, today, species.waterRequirement, species.getParasites());
    }

    /**
     * Generates a fresh plant with the needs the gardener chose.
     *
     * @param waterRequirement mm of water a day, kept within {@value #MIN_WATER}-{@value #MAX_WATER};
     *                         a plant that needs more than its species' usual amount dries out faster
     * @param parasites        the parasites it is vulnerable to (blank names are dropped)
     */
    public void plant(Species species, long seed, int baseLife, int baseMultiplier, double today,
                      int waterRequirement, List<String> parasites) {
        this.species = species;
        this.waterRequirement = Math.max(MIN_WATER, Math.min(MAX_WATER, waterRequirement));
        List<String> cleaned = new ArrayList<String>();
        if (parasites != null) {
            for (String parasite : parasites) {
                if (parasite != null && !parasite.trim().isEmpty()) cleaned.add(parasite.trim().toLowerCase(Locale.ROOT));
            }
        }
        this.parasites = Collections.unmodifiableList(cleaned);
        this.infestation = null;
        this.infestationStrength = 0;
        this.plantedDay = today;
        this.seed = seed;
        int life = Math.max(6, baseLife + species.lifeModifier);
        int multiplier = Math.max(2, baseMultiplier + species.multiplierModifier);
        this.glyphs = new BonsaiGenerator(seed, life, multiplier, species.leaves).grow(START_X, START_Y);
        this.grown = 0;
        this.matureTime = 0;
        this.health = 100;
        this.dead = false;
        this.empty = false;
        this.chops = 0;
        this.wasWilting = false;
        this.sprinklerOn = false;
        this.burning = 0;
        this.charred = false;
        GardenLog.info(GardenLog.Category.PLANT, "%s: planted a %s (%d growth steps, needs %d mm water a day, vulnerable to %s)",
                name, species.displayName, glyphs.size(), this.waterRequirement,
                this.parasites.isEmpty() ? "no parasites" : String.join(", ", this.parasites));
    }

    /**
     * Advances the plant's biology.
     *
     * @param dt          simulated seconds since the last tick
     * @param weather     the current weather; each species copes with it differently
     * @param season      the season, which speeds up or slows down growth and drying
     * @param temperature air temperature at this plot in °C (heaters raise it)
     * @return true when the tree should be auto-harvested
     */
    public boolean tick(double dt, Weather weather, GameClock.Season season, double temperature) {
        return tick(dt, weather, season, temperature, weather.rainfall);
    }

    /**
     * Same as {@link #tick(double, Weather, GameClock.Season, double)}, but with the rain that
     * falls this tick given explicitly ({@code rainfall} moisture per second) instead of taken
     * from the weather. The API uses this: its rain arrives as one measured soaking.
     */
    public boolean tick(double dt, Weather weather, GameClock.Season season, double temperature, double rainfall) {
        // soil dries out (faster in a drought, and some species are thirstier than others)
        double drain = DRAIN_RATE * weather.drainMultiplier * season.drain;
        if (weather == Weather.DROUGHT) drain *= species.droughtFactor;
        // a plant that needs more water than its species usually does uses it up faster
        drain *= (double) waterRequirement / species.waterRequirement;
        moisture = Math.max(0, moisture - drain * dt);
        moisture = Math.min(100, moisture + rainfall * dt);
        if (sprinklerOn) {
            moisture = Math.min(100, moisture + SPRINKLER_RATE * dt);
        }

        if (burning > 0) {
            burnDown(dt, weather);
        }
        if (dead || empty) {
            return false;
        }

        // everything that can hurt the tree this tick; the biggest one gets the blame if it dies
        double damage = 0;
        double worst = 0;
        String cause = null;
        double drought = moisture < WILT_BELOW ? WILT_DAMAGE : 0;
        double wind = weather.windy ? species.windDamage : 0;
        double rot = weather == Weather.RAIN && moisture > WATERLOGGED ? species.rotDamage : 0;
        double frost = temperature < 0 ? species.frostDamage : 0;
        double fire = burning > 0 ? FIRE_DAMAGE : 0;
        double heat = temperature > HEAT_LIMIT ? species.heatDamage : 0;
        double pests = infestation != null ? PARASITE_DAMAGE * infestationStrength : 0;
        double[] amounts = {drought, wind, rot, frost, fire, heat, pests};
        String[] causes = {"drought (dry soil)", "windstorm", "root rot (waterlogged soil)", "frost", "fire", "heat stress",
                infestation + " infestation"};
        for (int i = 0; i < amounts.length; i++) {
            damage += amounts[i];
            if (amounts[i] > worst) {
                worst = amounts[i];
                cause = causes[i];
            }
        }
        if (damage > 0) {
            hurt(damage * dt, cause);
        } else if (!parasitesFed) {
            health = Math.min(100, health + recoveryRate * dt);
        }
        parasitesFed = false;

        boolean wilting = moisture < WILT_BELOW && !dead;
        if (wilting != wasWilting) {
            wasWilting = wilting;
            if (wilting) {
                GardenLog.warn(GardenLog.Category.PLANT, "%s (%s): wilting, soil only %.0f%% wet", name, species.displayName, moisture);
            } else if (!dead) {
                GardenLog.info(GardenLog.Category.PLANT, "%s (%s): recovered from wilting, soil %.0f%% wet", name, species.displayName, moisture);
            }
        }
        if (dead || wilting) {
            return false;
        }

        if (getState() == State.MATURE) {
            matureTime += dt;
            return matureTime >= HARVEST_AFTER;
        }

        // 40% speed when barely watered, 100% when soaked; some species love the rain
        double factor = 0.4 + 0.6 * (moisture - WILT_BELOW) / (100 - WILT_BELOW);
        if (weather == Weather.RAIN) factor *= species.rainGrowth;
        factor *= season.growth;
        grown = Math.min(glyphs.size(), grown + GROWTH_RATE * factor * dt);
        return false;
    }

    /** The fire dries the soil and slowly burns out; sprinklers and rain put it out faster. */
    private void burnDown(double dt, Weather weather) {
        moisture = Math.max(0, moisture - FIRE_DRYING * dt);
        double rate = 1;
        if (sprinklerOn) rate += SPRINKLER_DOUSE;
        if (weather == Weather.RAIN) rate += RAIN_DOUSE;
        burning -= rate * dt;
        if (dead) {
            // nothing left to burn
            burning = 0;
            charred = true;
        } else if (burning <= 0) {
            burning = 0;
            GardenLog.info(GardenLog.Category.PLANT, "%s (%s): the fire is out%s (health %.0f%%)", name, species.displayName,
                    sprinklerOn ? " thanks to the sprinkler" : weather == Weather.RAIN ? " thanks to the rain" : "", health);
        }
    }

    /**
     * Sets the tree on fire for about {@code seconds} simulated seconds (less with water on it).
     *
     * @return true if it caught fire (there is a living tree that wasn't already burning)
     */
    public boolean ignite(double seconds) {
        if (!hasTree() || burning > 0) return false;
        burning = seconds;
        GardenLog.alert(GardenLog.Category.PLANT, "%s (%s): ON FIRE (health %.0f%%)", name, species.displayName, health);
        return true;
    }

    /** A heavy blow, like a giant fist. */
    public void smash(double damage) {
        hurt(damage, "being smashed by the Hulk");
    }

    /** Set by the {@link WateringSystem}. */
    public void setSprinkler(boolean on) {
        sprinklerOn = on;
    }

    /** A bee hovering over the tree: growing trees grow a little faster. */
    public void pollinate(double dt) {
        if (getState() == State.GROWING) {
            grown = Math.min(glyphs.size(), grown + POLLINATION_RATE * dt);
        }
    }

    /** A cockroach eating the tree. */
    public void chew(double damage) {
        hurt(damage, "cockroach");
    }

    /** A parasite infestation feeding on the tree (API runs). */
    public void parasiteDamage(double damage, String parasite) {
        if (damage <= 0) return;
        parasitesFed = true;
        hurt(damage, parasite);
    }

    /** True if this plant is vulnerable to the parasite (any case, singular or plural). */
    public boolean isVulnerableTo(String parasite) {
        String wanted = Species.normalize(parasite);
        if (wanted.isEmpty()) return false;
        for (String known : parasites) {
            if (Species.normalize(known).equals(wanted)) return true;
        }
        return false;
    }

    /**
     * A parasite outbreak reaches this plant. Only a living plant vulnerable to it is infested;
     * if it already has parasites, the infestation gets stronger (up to twice a fresh one).
     *
     * @return true if the plant is now infested by it
     */
    public boolean infest(String parasite) {
        if (!hasTree() || !isVulnerableTo(parasite)) return false;
        if (infestation == null) {
            infestation = parasite.trim().toLowerCase(Locale.ROOT);
            infestationStrength = 1;
        } else {
            infestationStrength = Math.min(2, infestationStrength + 1);
        }
        return true;
    }

    /**
     * One spray of pesticide on the leaves: it kills {@code share} of the parasites. It never
     * restores health; the plant heals on its own once nothing is feeding on it.
     *
     * @return true if this spray cleared the infestation
     */
    public boolean spray(double share) {
        if (infestation == null) return false;
        infestationStrength *= 1 - Math.max(0, Math.min(1, share));
        if (infestationStrength >= INFESTATION_CLEARED) return false;
        infestation = null;
        infestationStrength = 0;
        return true;
    }

    /** Rain soaking into the bed all at once, in moisture percentage points. */
    public void soak(double amount) {
        if (amount > 0) moisture = Math.min(100, moisture + amount);
    }

    /** Water let out through a drain, in moisture percentage points. */
    public void drainWater(double amount) {
        if (amount > 0) moisture = Math.max(0, moisture - amount);
    }

    /**
     * Health regained per simulated second while nothing is hurting the tree. The default
     * ({@value #RECOVERY}/s, i.e. 20 a day) suits the GUI; API runs may slow it down.
     */
    public void setRecoveryRate(double perSecond) {
        recoveryRate = Math.max(0, perSecond);
    }

    public double getRecoveryRate() { return recoveryRate; }

    private void hurt(double damage, String cause) {
        if (dead || empty) return;
        lastDamage = cause;
        health = Math.max(0, health - damage);
        if (health == 0) {
            dead = true;
            sprinklerOn = false;
            infestation = null;
            infestationStrength = 0;
            GardenLog.alert(GardenLog.Category.PLANT, "%s (%s): DIED from %s", name, species.displayName, cause);
        }
    }

    /**
     * One swing of the axe at a dead tree.
     *
     * @return true when this chop felled it, leaving an empty bed
     */
    public boolean chop() {
        if (!dead) return false;
        chops++;
        if (chops < CHOPS_TO_FELL) return false;
        dead = false;
        empty = true;
        glyphs = Collections.emptyList();
        grown = 0;
        GardenLog.info(GardenLog.Category.PLANT, "%s: dead %s chopped down, bed is empty", name, species.displayName);
        return true;
    }

    /**
     * Manual watering, like using the watering can. A canful also puts out a fire.
     *
     * @return true if this put out a fire
     */
    public boolean water() {
        moisture = Math.min(100, moisture + MANUAL_WATER);
        if (burning <= 0) return false;
        burning = 0;
        return true;
    }

    public State getState() {
        if (dead) return State.DEAD;
        if (empty) return State.EMPTY;
        if (moisture < WILT_BELOW) return State.WILTING;
        if (grown >= glyphs.size()) return State.MATURE;
        return State.GROWING;
    }

    public String getStatusText() {
        if (burning > 0) return String.format("ON FIRE! Click to throw water on it. Health %.0f%%", health);
        switch (getState()) {
            case MATURE:
                return String.format("Ready to harvest (auto in %.0fs)", Math.max(0, HARVEST_AFTER - matureTime));
            case WILTING:
                return String.format("Wilting, needs water! Health %.0f%%", health);
            case DEAD:
                return String.format("Dead. Click to chop it down (%d/%d)", chops, CHOPS_TO_FELL);
            case EMPTY:
                return "Empty bed. Click to choose what to plant";
            default:
                return String.format("Growing %d%%", (int) (100 * getProgress()));
        }
    }

    public String getName() { return name; }
    public Species getSpecies() { return species; }
    public long getSeed() { return seed; }
    public List<Glyph> getGlyphs() { return glyphs; }
    public int getVisibleCount() { return (int) grown; }
    public double getMoisture() { return moisture; }
    public boolean isSprinklerOn() { return sprinklerOn; }
    public double getHealth() { return health; }
    public int getChops() { return chops; }
    /** This plant's own daily water requirement, in mm. */
    public int getWaterRequirement() { return waterRequirement; }
    /** The parasites this plant is vulnerable to (lower case; can't be changed from outside). */
    public List<String> getParasites() { return parasites; }
    /** The parasite feeding on it now, or null. */
    public String getInfestation() { return infestation; }
    /** 1 for a fresh infestation, up to 2; 0 when there is none. */
    public double getInfestationStrength() { return infestationStrength; }

    /** A living tree stands here (not dead, not chopped down). */
    public boolean hasTree() { return !dead && !empty; }
    public double getPlantedDay() { return plantedDay; }
    public String getLastDamage() { return lastDamage; }
    public boolean isBurning() { return burning > 0; }
    /** The tree burned to death; it's drawn as charcoal. */
    public boolean isCharred() { return charred; }

    public double getProgress() {
        return glyphs.isEmpty() ? 1 : grown / glyphs.size();
    }
}
