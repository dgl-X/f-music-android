package org.familymusic.client;

/** Captured on the UI thread; checked again only at delivery, never by the worker. */
final class QueuePreparationGuard {
    private final Object controller;
    private final String origin, cookie;
    private final int generation;
    private final String remoteDevice;
    private final long remoteEpoch;

    QueuePreparationGuard(Object controller, String origin, String cookie, int generation) {
        this(controller, origin, cookie, generation, "", 0);
    }

    QueuePreparationGuard(Object controller, String origin, String cookie, int generation,
                          String remoteDevice, long remoteEpoch) {
        this.remoteDevice = remoteDevice; this.remoteEpoch = remoteEpoch;
        this.controller = controller; this.origin = origin; this.cookie = cookie; this.generation = generation;
    }

    boolean accepts(Object currentController, String currentOrigin, String currentCookie,
                    int currentGeneration, boolean unavailable) {
        return accepts(currentController, currentOrigin, currentCookie, currentGeneration, unavailable, "", 0);
    }

    boolean accepts(Object currentController, String currentOrigin, String currentCookie,
                    int currentGeneration, boolean unavailable, String currentRemoteDevice, long currentRemoteEpoch) {
        return remoteDevice.equals(currentRemoteDevice) && remoteEpoch == currentRemoteEpoch && !unavailable
                && (!remoteDevice.isEmpty() || controller != null) && controller == currentController
                && origin.equals(currentOrigin) && cookie.equals(currentCookie) && generation == currentGeneration;
    }
}
