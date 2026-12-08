package garden;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;
import javafx.util.StringConverter;

/**
 * The window that opens when the gardener clicks an empty bed: choose what to plant and, if
 * they like, change its needs (water a day and the parasites it is vulnerable to). The fields
 * start with the chosen type's usual values.
 */
final class PlantDialog {

    /** What the gardener chose. */
    static final class Choice {
        final Species species;
        final int waterRequirement;
        final List<String> parasites;

        Choice(Species species, int waterRequirement, List<String> parasites) {
            this.species = species;
            this.waterRequirement = waterRequirement;
            this.parasites = parasites;
        }
    }

    private PlantDialog() {
    }

    /**
     * Shows the dialog and waits.
     *
     * @param suggested the type selected when it opens
     * @return the choice, or empty if the gardener cancelled
     */
    static Optional<Choice> show(Window owner, String plotName, Species suggested) {
        Dialog<Choice> dialog = new Dialog<Choice>();
        if (owner != null) dialog.initOwner(owner);
        dialog.setTitle("Plant " + plotName);
        dialog.setHeaderText("What should grow in " + plotName + "?");
        ButtonType plant = new ButtonType("Plant", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(plant, ButtonType.CANCEL);

        ChoiceBox<Species> type = new ChoiceBox<Species>();
        type.getItems().addAll(Species.values());
        type.setConverter(new StringConverter<Species>() {
            @Override public String toString(Species species) { return species == null ? "" : species.displayName; }
            @Override public Species fromString(String text) { return Species.fromName(text); }
        });
        Spinner<Integer> water = new Spinner<Integer>(Plot.MIN_WATER, Plot.MAX_WATER, suggested.waterRequirement);
        water.setEditable(true);
        water.setPrefWidth(90);
        TextField parasites = new TextField();
        parasites.setPrefColumnCount(26);
        parasites.setPromptText("e.g. aphids, spider mites");
        Label traits = new Label();
        traits.setWrapText(true);
        traits.setMaxWidth(340);

        type.getSelectionModel().selectedItemProperty().addListener((obs, old, species) -> {
            if (species == null) return;
            water.getValueFactory().setValue(species.waterRequirement);
            parasites.setText(String.join(", ", species.getParasites()));
            traits.setText(species.traits);
        });
        type.getSelectionModel().select(suggested);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.addRow(0, new Label("Plant type:"), type);
        grid.add(traits, 1, 1);
        grid.addRow(2, new Label("Water (mm a day):"), water);
        grid.addRow(3, new Label("Vulnerable to:"), parasites);
        grid.add(new Label("Separate parasites with commas; leave empty for none."), 1, 4);
        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(button -> {
            if (button != plant) return null;
            Integer litres = water.getValue();
            try {
                // the spinner only commits typed text on Enter, so read the editor too
                litres = Integer.parseInt(water.getEditor().getText().trim());
            } catch (NumberFormatException e) {
                // keep the spinner's value
            }
            return new Choice(type.getValue(), litres == null ? type.getValue().waterRequirement : litres,
                    split(parasites.getText()));
        });
        return dialog.showAndWait();
    }

    /** "aphids, Spider Mites,," becomes [aphids, spider mites]. */
    static List<String> split(String text) {
        List<String> names = new ArrayList<String>();
        if (text == null) return names;
        for (String part : text.split(",")) {
            String name = part.trim().toLowerCase(java.util.Locale.ROOT);
            if (!name.isEmpty() && !names.contains(name)) names.add(name);
        }
        return names;
    }
}
