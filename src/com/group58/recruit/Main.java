package com.group58.recruit;

/**
 * Default entry point: delegates to the JavaFX application ({@link FxMain}).
 * Use {@code com.group58.recruit.FxMain} directly if you prefer.
 */
public final class Main {

    public static void main(String[] args) {
        // Windows + Metal/Windows LAF: browsing shell folders (e.g. Documents) in
        // JFileChooser
        // can trigger JDK bug Win32ShellFolderManager2 / TimSort:
        // IllegalArgumentException: Comparison method violates its general contract!
        UIManager.put("FileChooser.useShellFolder", Boolean.FALSE);

        DemoDataResetService.resetAll();
        new MOService().reconcileOpenModulesThatAreFullOnDisk();
        new TAService().reconcileAutoRejectWhenTaAcceptanceCapReached();

        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
        });
    }

    private Main() {
    }
}
