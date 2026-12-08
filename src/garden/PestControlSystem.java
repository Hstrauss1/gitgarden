package garden;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Watches the pest sensors. When a cockroach has been feeding on a tree for a couple
 * of seconds (so a passing bug doesn't trigger it), a nozzle sprays a dose of pesticide
 * on it. The tank refills slowly, so a big infestation can outrun it; then cockroaches
 * have to be stomped by hand.
 *
 * Leaf sensors also watch for parasite infestations (aphids, mites and so on). Once one has
 * been confirmed, a leaf spray kills part of the parasites every second until they are gone.
 * Spraying never restores health: the plant heals on its own afterwards.
 */
public class PestControlSystem extends GardenModule {

    /** Simulated seconds a roach must be feeding before the system sprays it. */
    private static final double CONFIRM_SECONDS = 2;
    private static final double TANK_SIZE = 100;
    private static final double DOSE = 15;
    private static final double REFILL_PER_SECOND = 0.6;
    /** Simulated seconds before the leaf sensors notice an infestation (about 2.4 hours). */
    public static final double LEAF_DETECT_SECONDS = 1.0;
    public static final double LEAF_SPRAY_EVERY = 1.0;
    /** Share of the parasites each leaf spray kills. */
    public static final double LEAF_SPRAY_KILLS = 0.4;

    private final PestSensor sensor;
    private final Map<Pest, Double> watching = new HashMap<Pest, Double>();
    private double tank = TANK_SIZE;
    private int killed;
    private boolean warnedEmpty;
    /** Infested plants the leaf sensors are watching: seconds since infested, or since the last spray once found. */
    private final Map<Plot, Double> infested = new HashMap<Plot, Double>();
    private final Map<Plot, Boolean> found = new HashMap<Plot, Boolean>();
    private int cleared;
    private final Garden garden;

    public PestControlSystem(Garden garden) {
        super("Pest control", "Pest sensors spot cockroaches feeding on a tree and spray them with pesticide.",
                GardenLog.Category.PEST);
        sensor = new PestSensor(garden);
        this.garden = garden;
    }

    /** Living plants with parasites feeding on them right now. */
    private int countInfested() {
        int n = 0;
        for (Plot plot : garden.getPlots()) {
            if (plot.getInfestation() != null) n++;
        }
        return n;
    }

    @Override
    protected void run(double dt, Garden garden) {
        sprayLeaves(dt, garden);
        tank = Math.min(TANK_SIZE, tank + REFILL_PER_SECOND * dt);
        if (tank >= DOSE) warnedEmpty = false;

        List<Pest> feeding = sensor.detect();
        // forget roaches that left, died or were stomped
        for (Iterator<Pest> it = watching.keySet().iterator(); it.hasNext(); ) {
            if (!feeding.contains(it.next())) it.remove();
        }

        for (Pest roach : feeding) {
            Double seen = watching.get(roach);
            if (seen == null) {
                watching.put(roach, 0.0);
                GardenLog.warn(getCategory(), "Pest sensor: cockroach feeding on %s (health %.0f%%)",
                        roach.getMealName(), roach.getMealHealth());
                continue;
            }
            double time = seen + dt;
            watching.put(roach, time);
            if (time < CONFIRM_SECONDS) continue;

            if (tank >= DOSE) {
                tank -= DOSE;
                killed++;
                watching.remove(roach);
                Wildlife wildlife = garden.getWildlife();
                if (wildlife != null) wildlife.exterminate(roach);
                GardenLog.info(getCategory(), "Pesticide sprayed on %s: cockroach killed (tank %.0f%%)",
                        roach.getMealName(), tank / TANK_SIZE * 100);
            } else if (!warnedEmpty) {
                warnedEmpty = true;
                GardenLog.alert(getCategory(), "Pesticide tank empty (%.0f%%): stomp the cockroach on %s by hand",
                        tank / TANK_SIZE * 100, roach.getMealName());
            }
        }
    }

    /** Finds infested plants and sprays each one every {@link #LEAF_SPRAY_EVERY} seconds until it is clear. */
    private void sprayLeaves(double dt, Garden garden) {
        for (Plot plot : garden.getPlots()) {
            if (plot.getInfestation() == null) {
                infested.remove(plot);
                found.remove(plot);
                continue;
            }
            double time = (infested.containsKey(plot) ? infested.get(plot) : 0) + dt;
            if (!found.containsKey(plot)) {
                if (time < LEAF_DETECT_SECONDS) {
                    infested.put(plot, time);
                    continue;
                }
                found.put(plot, true);
                GardenLog.warn(getCategory(), "Leaf sensor: %s on %s (%s, health %.0f%%); spraying",
                        plot.getInfestation(), plot.getName(), plot.getSpecies().displayName, plot.getHealth());
                time = LEAF_SPRAY_EVERY;   // first spray right away
            }
            if (time < LEAF_SPRAY_EVERY) {
                infested.put(plot, time);
                continue;
            }
            infested.put(plot, 0.0);
            String parasite = plot.getInfestation();
            if (plot.spray(LEAF_SPRAY_KILLS)) {
                cleared++;
                infested.remove(plot);
                found.remove(plot);
                GardenLog.info(getCategory(), "%s cleared from %s; it heals on its own from here (health %.0f%%)",
                        parasite, plot.getName(), plot.getHealth());
            }
        }
    }

    @Override
    protected void shutDown(Garden garden) {
        watching.clear();
        infested.clear();
        found.clear();
        GardenLog.warn(getCategory(), "Pest control off: cockroaches must be stomped by hand");
    }

    @Override
    public String getStatus() {
        int pests = (int) sensor.read();
        if (!isEnabled()) return "OFF - " + pests + " cockroaches feeding, " + countInfested() + " plants infested and untreated";
        return String.format("Tank %.0f%% · %d feeding now · %d killed · %d infested · %d cleared",
                tank / TANK_SIZE * 100, pests, killed, countInfested(), cleared);
    }

    public int getKilled() { return killed; }
    /** Parasite infestations the leaf spray has cleared. */
    public int getCleared() { return cleared; }
    public double getTankPercent() { return tank / TANK_SIZE * 100; }
}
