package top.qwind.mykei.client;

public final class CodeBlockLayout {
    private static final int RIGHT_MARGIN = 4;
    private static final int VERTICAL_MARGIN = 1;
    private static final int MIN_BUTTON_WIDTH = 24;

    public record Rect(int x, int y, int w, int h) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private CodeBlockLayout() {
    }

    public static Rect copyButton(int blockX, int blockY, int blockWidth, int rowHeight, int buttonWidth) {
        int width = Math.max(MIN_BUTTON_WIDTH, buttonWidth);
        int height = Math.max(10, rowHeight - VERTICAL_MARGIN * 2);
        return new Rect(blockX + blockWidth - width - RIGHT_MARGIN,
                blockY + VERTICAL_MARGIN, width, height);
    }

    public static boolean hit(Rect rect, double mouseX, double mouseY) {
        return rect != null && rect.contains(mouseX, mouseY);
    }
}
