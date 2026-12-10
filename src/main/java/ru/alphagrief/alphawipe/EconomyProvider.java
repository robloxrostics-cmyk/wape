package ru.alphagrief.alphawipe;

/**
 * Implement this interface for a known economy plugin using its supported API.
 * Implementations must handle online and offline player accounts safely.
 */
public interface EconomyProvider {
    String getName();
    int resetAllBalances(double amount) throws Exception;
}
