package net.dvmn2.resourcemanager.client;

import net.dvmn2.resourcemanager.client.group.ModItemGroups;
import net.dvmn2.resourcemanager.client.scanner.ResourcePackModelScanner;
import net.fabricmc.api.ClientModInitializer;

/**
 * Client entry point of the mod.
 * <p>
 * The mod is a debugging aid: it scans the installed resource packs and lists what they provide
 * (item models, custom model data variants, custom name variants, armor variants) in four creative
 * inventory tabs, plus tabs that the packs define themselves. It has no gameplay logic and does not talk to
 * servers.
 * <p>
 * This class only registers; the work happens in {@link ModItemGroups} and {@link ResourcePackModelScanner}.
 * Runs once on the client thread while the game starts.
 */
public final class ResourceManagerClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ModItemGroups.registerAll();
        ResourcePackModelScanner.register();
    }
}
