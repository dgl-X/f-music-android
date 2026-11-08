package org.familymusic.client;

final class PlaybackRestoreGuard {
    private final Object controller;
    private final String origin, cookie;
    private final int generation;
    PlaybackRestoreGuard(Object controller, String origin, String cookie, int generation) {
        this.controller = controller; this.origin = origin; this.cookie = cookie; this.generation = generation;
    }
    boolean accepts(Object currentController, String currentOrigin, String currentCookie,
                    int currentGeneration, int itemCount, boolean remoteOrPreparing) {
        return controller != null && controller == currentController && origin.equals(currentOrigin)
                && cookie.equals(currentCookie) && generation == currentGeneration
                && itemCount == 0 && !remoteOrPreparing;
    }
}
