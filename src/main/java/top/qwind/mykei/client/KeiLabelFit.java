package top.qwind.mykei.client;

final class KeiLabelFit {
    private KeiLabelFit() {
    }

    static String choose(String full, String shortText, int fullWidth, int shortWidth, int budget) {
        if (fullWidth <= budget) {
            return full;
        }
        if (shortWidth <= budget) {
            return shortText;
        }
        return full;
    }
}
