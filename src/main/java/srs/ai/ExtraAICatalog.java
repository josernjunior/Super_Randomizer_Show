package srs.ai;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 1.3 - Extra AIs: the 25 behaviors, in the order the settings screen shows them, with their names
 * (Portuguese with accents, English) and which of them move the mob.
 */
public final class ExtraAICatalog {

    public static final String ENEMIES = "enemies";
    public static final String NOBOSS = "noboss";
    public static final String WITHNPCS = "withnpcs";

    /** {id, pt, en} */
    public static final String[][] ROWS = {
            {"quantumhopper", "Saltitante Qu\u00e2ntico", "Quantum Hopper"},
            {"runawaybull", "Touro Desgovernado", "Runaway Bull"},
            {"strategiccoward", "Covarde Estrat\u00e9gico", "Strategic Coward"},
            {"pebbleshower", "Chuva de Pedrinhas", "Pebble Shower"},
            {"furiousfan", "Leque Furioso", "Furious Fan"},
            {"stoneskin", "Pele de Pedra", "Stoneskin"},
            {"lastgasp", "\u00daltimo Suspiro", "Last Gasp"},
            {"livingboomerang", "Bumerangue Vivo", "Living Boomerang"},
            {"slipperydancer", "Dan\u00e7arino Esquivo", "Slippery Dancer"},
            {"littlevampire", "Vampirinho", "Little Vampire"},
            {"chillingtouch", "Toque Gelado", "Chilling Touch"},
            {"shortfuse", "Pavio Curto", "Short Fuse"},
            {"shyghost", "Fantasma T\u00edmido", "Shy Ghost"},
            {"hyperactive", "Hiperativo", "Hyperactive"},
            {"zigzag", "Zigue-Zague", "Zigzag"},
            {"nurseoncall", "Enfermeiro de Plant\u00e3o", "Nurse on Call"},
            {"warcry", "Grito de Guerra", "War Cry"},
            {"blazingtrail", "Rastro Flamejante", "Blazing Trail"},
            {"porcupine", "Porco-Espinho", "Porcupine"},
            {"stubbornmule", "Teimoso como Mula", "Stubborn as a Mule"},
            {"steadyorbit", "\u00d3rbita Padr\u00e3o", "Steady Orbit"},
            {"spiralorbit", "\u00d3rbita Espiral", "Spiral Orbit"},
            {"brainsucker", "Sugador de C\u00e9rebros", "Brain Sucker"},
            {"hitandrun", "Bate e Corre", "Hit and Run"},
            {"ninelives", "Sete Vidas", "Nine Lives"},
    };

    public static final List<String> IDS;
    public static final String DEFAULT_LIST;

    /** AIs that move the mob: they stay out for a mob that doesn't walk and for worm heads. */
    public static final Set<String> MOVEMENT = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "quantumhopper", "runawaybull", "strategiccoward", "livingboomerang", "slipperydancer", "zigzag", "steadyorbit",
            "spiralorbit", "brainsucker", "hitandrun")));

    static {
        List<String> ids = new ArrayList<String>();
        StringBuilder joined = new StringBuilder();
        for (String[] row : ROWS) {
            ids.add(row[0]);
            if (joined.length() > 0) joined.append(',');
            joined.append(row[0]);
        }
        IDS = Collections.unmodifiableList(ids);
        DEFAULT_LIST = joined.toString();
    }

    private ExtraAICatalog() {
    }

    /** The Portuguese name without accents, for the spoiler, logs and chat. */
    public static String plainName(String id) {
        for (String[] row : ROWS) {
            if (row[0].equals(id)) return strip(row[1]);
        }
        return id;
    }

    private static String strip(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }
}
