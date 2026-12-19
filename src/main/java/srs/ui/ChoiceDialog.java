package srs.ui;

import necesse.engine.window.GameWindow;
import necesse.engine.window.WindowManager;
import necesse.gfx.forms.Form;
import necesse.gfx.forms.components.FormInputSize;
import necesse.gfx.forms.components.FormLabel;
import necesse.gfx.forms.components.FormTextButton;
import necesse.gfx.gameFont.FontOptions;
import necesse.gfx.ui.ButtonColor;

/**
 * A small centered dialog with a message and up to 3 buttons (the mods menu's ConfirmationForm only has 2).
 * One instance is added to the mods menu and reused: {@link #setup} swaps its message and buttons.
 */
public class ChoiceDialog extends Form {

    private static final int WIDTH = 540;
    private static final int PADDING = 10;
    private static final int BUTTON_HEIGHT = 32;
    private static final int MAX_BUTTONS = 3;

    private final FormTextButton[] buttons = new FormTextButton[MAX_BUTTONS];
    private final Runnable[] actions = new Runnable[MAX_BUTTONS];
    private FormLabel message;

    public ChoiceDialog(String name) {
        super(name, WIDTH, 120);
        for (int i = 0; i < MAX_BUTTONS; i++) {
            final int index = i;
            buttons[i] = addComponent(new FormTextButton("", 0, 0, 100, FormInputSize.SIZE_32, ButtonColor.BASE));
            buttons[i].onClicked(e -> {
                if (actions[index] != null) actions[index].run();
            });
        }
    }

    /** Sets the message and the buttons (1 to 3, left to right) and resizes the dialog to fit. */
    public void setup(String text, String[] labels, Runnable[] onClick) {
        if (message != null) removeComponent(message);
        message = addComponent(new FormLabel(text, new FontOptions(16), 0, WIDTH / 2, PADDING, WIDTH - 2 * PADDING));
        int count = Math.min(MAX_BUTTONS, labels.length);
        int height = PADDING + Math.max(20, message.getHeight()) + PADDING + BUTTON_HEIGHT + PADDING;
        int gap = 6;
        int width = (WIDTH - 2 * PADDING - gap * (count - 1)) / count;
        for (int i = 0; i < MAX_BUTTONS; i++) {
            boolean used = i < count;
            buttons[i].setActive(used);
            if (!used) {
                actions[i] = null;
                buttons[i].setPosition(-1000, -1000);
                continue;
            }
            buttons[i].setText(labels[i]);
            buttons[i].setWidth(width);
            buttons[i].setPosition(PADDING + i * (width + gap), height - PADDING - BUTTON_HEIGHT);
            actions[i] = onClick[i];
        }
        setHeight(height);
        GameWindow window = WindowManager.getWindow();
        if (window != null) setPosMiddle(window.getHudWidth() / 2, window.getHudHeight() / 2);
    }

    @Override
    public void onWindowResized(GameWindow window) {
        super.onWindowResized(window);
        setPosMiddle(window.getHudWidth() / 2, window.getHudHeight() / 2);
    }
}
