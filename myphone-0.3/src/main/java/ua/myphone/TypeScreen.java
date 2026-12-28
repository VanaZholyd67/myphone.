package ua.myphone;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class TypeScreen extends Screen {
    private final String to;
    private TextFieldWidget input;

    TypeScreen(String to) { super(Text.literal("Message")); this.to = to; }

    @Override
    protected void init() {
        input = new TextFieldWidget(textRenderer, width / 2 - 100, height - 60, 200, 18, Text.literal(""));
        input.setMaxLength(200);
        addDrawableChild(input);
        setInitialFocus(input);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            Phone.send(to, input.getText());
            close();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override public void renderBackground(DrawContext ctx, int x, int y, float delta) {}
    @Override public boolean shouldPause() { return false; }
}
