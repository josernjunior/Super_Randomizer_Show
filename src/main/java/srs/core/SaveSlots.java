package srs.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.DateFormat;
import java.util.Date;
import srs.SRSSettings;

/**
 * The 7 save slots of the settings screen: one file each next to the mod cfg, {@code <modID>-save<N>.cfg}.
 * Layout: a {@code nome=} line, a {@code data=} line, then {@link SRSSettings#toScript()}. A missing file is
 * an empty slot, a file that can't be parsed is unreadable, and keys a file lacks keep their default values.
 */
public final class SaveSlots {

    public static final int COUNT = 7;

    public enum State { EMPTY, OK, UNREADABLE }

    public static final class Slot {
        public final State state;
        public final String name;
        public final String date;
        public final SRSSettings settings;

        Slot(State state, String name, String date, SRSSettings settings) {
            this.state = state;
            this.name = name;
            this.date = date;
            this.settings = settings;
        }
    }

    private final File dir;

    public SaveSlots() {
        this(SRS.configDir());
    }

    public SaveSlots(File dir) {
        this.dir = dir;
    }

    public File file(int n) {
        return new File(dir, SRS.modID() + "-save" + n + ".cfg");
    }

    public Slot read(int n) {
        File f = file(n);
        if (!f.isFile()) return new Slot(State.EMPTY, null, null, null);
        try {
            String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            String[] lines = text.split("\r?\n", 3);
            if (lines.length < 3 || !lines[0].startsWith("nome=") || !lines[1].startsWith("data=")) return unreadable();
            SRSSettings s = new SRSSettings();
            if (!s.applyScript(lines[2])) return unreadable();
            return new Slot(State.OK, lines[0].substring(5), lines[1].substring(5), s);
        } catch (Throwable e) {
            return unreadable();
        }
    }

    private static Slot unreadable() {
        return new Slot(State.UNREADABLE, null, null, null);
    }

    public boolean write(int n, SRSSettings s, boolean portuguese) {
        try {
            String name = Presets.matchName(s, portuguese).replace('\n', ' ').replace('\r', ' ');
            String date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date()).replace('\n', ' ');
            String text = "nome=" + name + "\ndata=" + date + "\n" + s.toScript();
            if (!dir.isDirectory() && !dir.mkdirs()) return false;
            File target = file(n);
            File tmp = new File(dir, target.getName() + ".tmp");
            Files.write(tmp.toPath(), text.getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Deletes the slot's file. An already empty slot counts as deleted. */
    public boolean delete(int n) {
        File f = file(n);
        return !f.exists() || f.delete();
    }
}
