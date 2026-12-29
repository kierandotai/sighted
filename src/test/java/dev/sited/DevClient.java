package dev.sited;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public final class DevClient
{
    public static void main(String[] args) throws Exception
    {
        ExternalPluginManager.loadBuiltin(SitedPlugin.class);
        RuneLite.main(args);
    }
}
