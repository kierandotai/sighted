package dev.sited;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("sited")
public interface SitedConfig extends Config
{
    String LIVE = "https://sited-test-1dd011e640.kieran-ai.workers.dev";
    String WARNING = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers";
    @ConfigItem(
        keyName = "enabled", name = "Community feed", position = 0,
        description = "Reads public reports. Manual shares publish target, world, approximate area, direction and tier. Loot includes quantity, estimated value and time left.",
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

    @ConfigItem(keyName = "petLookup", name = "Look up pet counts", position = 4,
        description = "On Pet info, send a hash of the owner's name and pet to Sighted. Independent of the feed. Publishing your own count is separate.",
        warning = WARNING)
    default boolean petLookup() { return false; }

    enum Banner { ANIMATED, STATIC, OFF }

    @ConfigItem(keyName = "banner", name = "Sighting banner", position = 3,
        description = "Top-left notification for new chat alerts. Type ::sighted to preview it privately.")
    default Banner banner() { return Banner.ANIMATED; }
}
