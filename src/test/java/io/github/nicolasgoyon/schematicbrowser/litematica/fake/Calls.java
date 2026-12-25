package io.github.nicolasgoyon.schematicbrowser.litematica.fake;

import java.util.ArrayList;
import java.util.List;

/** The record of the calls to the fake Litematica classes. */
public final class Calls {
    public static final List<String> LOG = new ArrayList<>();
    public static boolean failRead;

    private Calls() {
    }

    public static void reset() {
        LOG.clear();
        failRead = false;
    }
}
