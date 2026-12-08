package garden;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * A plant's own needs (water a day, parasites it is vulnerable to), which the gardener can set
 * when planting by hand, and the GUI's parasite outbreaks with pest control's leaf spray.
 */
class PlantNeedsTest {

    private static final double EPS = 1e-9;
    private static final GameClock.Season SPRING = GameClock.Season.SPRING;
    private static final double MILD = 20;

    private static Plot planted(Species species, double moisture, int water, List<String> parasites) {
        Plot plot = new Plot("Test plot", moisture);
        plot.plant(species, 42L, 16, 3, 0, water, parasites);
        return plot;
    }

    @Test
    void plantingWithoutChoicesUsesTheSpeciesNeeds() {
        Plot plot = new Plot("Test plot", 60);
        plot.plant(Species.TOMATO, 42L, 16, 3, 0);
        assertEquals(30, plot.getWaterRequirement());
        assertEquals(Species.TOMATO.getParasites(), plot.getParasites());
    }

    @Test
    void chosenNeedsAreKeptCleanedAndCannotBeChangedFromOutside() {
        Plot plot = planted(Species.ROSE, 60, 500, Arrays.asList(" Thrips ", "", null, "APHIDS"));
        assertEquals(Plot.MAX_WATER, plot.getWaterRequirement());
        assertEquals(Arrays.asList("thrips", "aphids"), plot.getParasites());
        assertThrows(UnsupportedOperationException.class, () -> plot.getParasites().add("mites"));
        assertEquals(Plot.MIN_WATER, planted(Species.ROSE, 60, -5, null).getWaterRequirement());
    }

    @Test
    void aThirstierPlantDriesFaster() {
        // Juniper usually needs 10 mm; one set to 20 mm uses its water twice as fast
        Plot usual = planted(Species.JUNIPER, 60, 10, Species.JUNIPER.getParasites());
        Plot thirsty = planted(Species.JUNIPER, 60, 20, Species.JUNIPER.getParasites());
        usual.tick(1.0, Weather.CLEAR, SPRING, MILD);
        thirsty.tick(1.0, Weather.CLEAR, SPRING, MILD);
        assertEquals(2 * (60 - usual.getMoisture()), 60 - thirsty.getMoisture(), EPS);
    }

    @Test
    void onlyThePlantsOwnParasitesInfestIt() {
        // a rose the gardener says is vulnerable only to thrips
        Plot plot = planted(Species.ROSE, 60, 20, Collections.singletonList("thrips"));
        assertFalse(plot.infest("aphids"));          // roses usually are, but not this one
        assertTrue(plot.infest("Thrip"));            // any case, singular or plural
        assertEquals("thrip", plot.getInfestation());
        assertEquals(1, plot.getInfestationStrength(), EPS);
        assertTrue(plot.infest("thrips"));
        assertTrue(plot.infest("thrips"));
        assertEquals(2, plot.getInfestationStrength(), EPS);   // builds up to twice a fresh one
    }

    @Test
    void anInfestationEatsHealthAndStopsHealing() {
        Plot plot = planted(Species.JUNIPER, 60, 10, Species.JUNIPER.getParasites());
        plot.infest("spider mites");
        plot.tick(1.0, Weather.CLEAR, SPRING, MILD);
        assertEquals(100 - Plot.PARASITE_DAMAGE, plot.getHealth(), EPS);
        assertEquals("spider mites infestation", plot.getLastDamage());
    }

    @Test
    void sprayingClearsParasitesButNeverHeals() {
        Plot plot = planted(Species.JUNIPER, 60, 10, Species.JUNIPER.getParasites());
        plot.infest("scale insects");
        plot.tick(2.0, Weather.CLEAR, SPRING, MILD);
        double hurt = plot.getHealth();
        int sprays = 0;
        while (plot.getInfestation() != null) {
            plot.spray(PestControlSystem.LEAF_SPRAY_KILLS);
            sprays++;
            assertEquals(hurt, plot.getHealth(), EPS);
        }
        assertEquals(4, sprays);
        assertNull(plot.getInfestation());
        plot.tick(1.0, Weather.CLEAR, SPRING, MILD);
        assertEquals(hurt + Plot.RECOVERY, plot.getHealth(), EPS);   // heals on its own afterwards
    }

    @Test
    void anOutbreakInfestsOnlyVulnerableLivingPlants() {
        Garden garden = new Garden();
        Pipe pipe = new Pipe("Row 1");
        Plot cherry = new Plot("Plot 1", 60);
        Plot pine = new Plot("Plot 2", 60);
        Plot custom = new Plot("Plot 3", 60);
        cherry.plant(Species.CHERRY, 1L, 16, 3, 0);
        pine.plant(Species.PINE, 2L, 16, 3, 0);
        custom.plant(Species.JUNIPER, 3L, 16, 3, 0, 10, Collections.singletonList("caterpillars"));
        pipe.add(cherry);
        pipe.add(pine);
        pipe.add(custom);
        garden.addPipe(pipe);

        assertEquals(2, garden.outbreak("caterpillars"));
        assertEquals("caterpillars", cherry.getInfestation());
        assertNull(pine.getInfestation());
        assertEquals("caterpillars", custom.getInfestation());
        assertEquals(0, garden.outbreak("locusts"));
        assertTrue(garden.knownParasites().contains("caterpillars"));
        assertTrue(garden.knownParasites().contains("hornworms"));
    }

    @Test
    void pestControlFindsAndClearsAnOutbreakAndItKillsWithoutIt() {
        for (boolean on : new boolean[]{true, false}) {
            Garden garden = new Garden();
            Pipe pipe = new Pipe("Row 1");
            Plot plot = new Plot("Plot 1", 80);
            plot.plant(Species.CHERRY, 1L, 16, 3, 0);
            pipe.add(plot);
            garden.addPipe(pipe);
            if (!on) garden.getPestControl().setEnabled(false, garden);
            garden.outbreak("aphids");
            for (int i = 0; i < 400 && plot.hasTree(); i++) {   // 100 simulated seconds, 10 days
                plot.water();
                garden.getPestControl().update(0.25, garden);
                plot.tick(0.25, Weather.CLEAR, SPRING, MILD);
            }
            if (on) {
                assertNull(plot.getInfestation());
                assertEquals(1, garden.getPestControl().getCleared());
                assertTrue(plot.hasTree());
            } else {
                assertFalse(plot.hasTree());
                assertEquals("aphids infestation", plot.getLastDamage());
            }
        }
    }
}
