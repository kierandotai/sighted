package dev.sited;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("sited")
public interface SitedConfig extends Config
{
    String LIVE = "https://sighted.kieran-ai.workers.dev";
    String PLAYTEST = "https://sited-test-1dd011e640.kieran-ai.workers.dev";
    String WARNING = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers";
    @ConfigItem(
        keyName = "enabled", name = "Community feed", position = 0,
        description = "Receives public reports. Flags send a report ID. Network hashes limit abuse. Manual shares publish target, world, approximate area, direction and tier. Loot includes quantity, estimated value and time left.",
        warning = WARNING
    )
    default boolean enabled() { return false; }

    @ConfigItem(
        keyName = "server", name = "Feed server", position = 1,
        description = "Use a trusted HTTPS origin or the local development server. This server receives your IP and manual reports."
    )
    default String server() { return LIVE; }

    @ConfigItem(keyName = "alerts", name = "Chat alerts", position = 2,
        description = "With Community feed enabled, check for new sightings while playing, even with the sidebar closed. Rare only includes stars and rare implings.")
    default ChatAlerts.Mode alerts() { return ChatAlerts.Mode.ALL_WORLDS; }

    enum Banner { ANIMATED, STATIC, OFF }

    @ConfigItem(keyName = "banner", name = "Sighting banner", position = 3,
        description = "Top-left notification for new chat alerts. Type ::sighted to preview it privately.")
    default Banner banner() { return Banner.ANIMATED; }
}
