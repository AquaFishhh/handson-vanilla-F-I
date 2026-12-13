package com.pockyl.handson_vanilla.client;

import com.pockyl.handson_vanilla.HandsOnVanilla;

/**
 * Whether the server sent the player's recipe book on joining. A vanilla server always does; one that keeps it back
 * (Recipe Essentials' {@code recipebookShowAll}, which shows every recipe in vanilla's screen only) leaves the client's book
 * empty, so the station books show every recipe instead of none.
 */
public final class RecipeBookSent {
    private static boolean sent = true;
    private static boolean logged;

    private RecipeBookSent() {
    }

    /** A world or server was joined: its recipe book is still to come. */
    public static void joined() {
        sent = false;
        logged = false;
    }

    /** The server's recipe book came. */
    public static void arrived() {
        sent = true;
    }

    /** Whether this server kept the recipe book back, said once in the log so a report's latest.log names it. */
    static boolean keptBack() {
        if (!sent && !logged) {
            logged = true;
            HandsOnVanilla.LOGGER.info("The server sent no recipe book (as with Recipe Essentials' recipebookShowAll): "
                    + "the station recipe books show every recipe");
        }
        return !sent;
    }
}
