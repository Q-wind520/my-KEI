package top.qwind.mykei.client;

final class MarkdownTableLayout {
    static final int CELL_PADDING_X = 4;
    static final int BORDER = 1;

    private MarkdownTableLayout() {
    }

    static int paddingX(int columnCount, int availableWidth) {
        if (columnCount <= 0) {
            return CELL_PADDING_X;
        }
        int padding = CELL_PADDING_X;
        while (padding > 0 && availableWidth - BORDER * 2 - columnCount * padding * 2 < columnCount) {
            padding--;
        }
        return padding;
    }

    static int[] columnContentWidths(int[] naturalWidths, int availableWidth) {
        if (naturalWidths == null || naturalWidths.length == 0) {
            return new int[0];
        }
        int count = naturalWidths.length;
        int available = Math.max(1, availableWidth);
        int renderable = Math.min(count, Math.max(1, available - BORDER * 2));
        int padding = paddingX(renderable, available);
        int overhead = BORDER * 2 + renderable * padding * 2;
        int inner = Math.max(renderable, available - overhead);
        int minWidth = Math.max(1, Math.min(12, inner / (renderable * 2)));
        int remaining = Math.max(0, inner - minWidth * renderable);
        int[] widths = new int[renderable];
        long totalWeight = 0;
        for (int i = 0; i < renderable; i++) {
            totalWeight += Math.max(1, naturalWidths[i]);
        }
        double[] fractions = new double[renderable];
        int used = 0;
        for (int i = 0; i < renderable; i++) {
            double exact = remaining * (Math.max(1, naturalWidths[i]) / (double) totalWeight);
            int base = (int) Math.floor(exact);
            widths[i] = minWidth + base;
            used += widths[i];
            fractions[i] = exact - base;
        }
        int leftover = inner - used;
        boolean[] bumped = new boolean[renderable];
        while (leftover > 0) {
            int best = -1;
            for (int i = 0; i < renderable; i++) {
                if (!bumped[i] && (best == -1 || fractions[i] > fractions[best])) {
                    best = i;
                }
            }
            if (best == -1) {
                for (int i = 0; i < renderable && leftover > 0; i++) {
                    widths[i]++;
                    leftover--;
                }
                break;
            }
            bumped[best] = true;
            widths[best]++;
            leftover--;
        }
        return widths;
    }
}
