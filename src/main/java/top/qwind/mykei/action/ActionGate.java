package top.qwind.mykei.action;

public interface ActionGate {
    boolean ensureWritableVisible();

    ActionController controller();

    default void onMutatingToolStarted(String toolName) {
    }

    static ActionGate noop() {
        return new ActionGate() {
            private final ActionController controller = new ActionController();

            @Override
            public boolean ensureWritableVisible() {
                return true;
            }

            @Override
            public ActionController controller() {
                return controller;
            }
        };
    }
}
