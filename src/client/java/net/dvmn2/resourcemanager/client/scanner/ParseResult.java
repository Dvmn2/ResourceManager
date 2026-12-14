package net.dvmn2.resourcemanager.client.scanner;

/**
 * Outcome of parsing one resource of a resource pack.
 * <p>
 * Shared by {@link ItemDefinitionParser}, {@link EquipmentAssetParser} and {@link GroupParser}.
 * Used on the client thread.
 */
enum ParseResult {

    /** The resource was parsed, or deliberately skipped because it is not interesting. */
    OK,

    /** The resource could not be read or had an unexpected structure. */
    UNREADABLE
}
