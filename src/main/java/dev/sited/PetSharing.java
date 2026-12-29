package dev.sited;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Text;

// Only a local player's deliberate share creates a receipt. No nearby player history.
final class PetSharing
{
    private static final String GROUP = "sightedpets";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final ConfigManager config;

    PetSharing(ConfigManager config) { this.config = config; }

    static final class Request
    {
        final String op;
        final String id;
        final String token;
        final Integer count;

        Request(String op, String id, String token, Integer count)
        {
            this.op = op;
            this.id = id;
            this.token = token;
            this.count = count;
        }
    }

    static String id(String owner, int pet)
    {
        String name = Text.standardize(owner).replace('_', ' ').toLowerCase(Locale.ROOT);
        String key = "sighted-pet-v1/" + PetInfo.family(pet) + "/" + name;
        try
        {
            return hex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
        }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private static String hex(byte[] bytes)
    {
        StringBuilder result = new StringBuilder();
        for (byte b : bytes) result.append(Integer.toHexString(256 + (b & 255)), 1, 3);
        return result.toString();
    }

    static Request lookup(PetInfo pet) { return new Request("lookup", id(pet.owner, pet.id), null, null); }

    private String key(PetInfo pet) { return "published" + PetInfo.family(pet.id); }

    private String receipt(PetInfo pet)
    {
        if (config.getRSProfileKey() == null) return null;
        String saved = config.getRSProfileConfiguration(GROUP, key(pet));
        if (saved == null || !saved.matches("[0-9a-f]{128}:[0-9]{13}")) return null;
        return Long.parseLong(saved.substring(129)) > System.currentTimeMillis() ? saved : null;
    }

    boolean shared(PetInfo pet) { return receipt(pet) != null; }

    // Persist the removal key before sending, even if the reply gets lost.
    Request prepare(PetInfo pet, boolean remove)
    {
        if (!pet.own || pet.owner == null || config.getRSProfileKey() == null) return null;
        String previous = receipt(pet);
        if (remove)
        {
            if (previous == null) return null;
            return new Request("remove", previous.substring(0, 64), previous.substring(64, 128), null);
        }
        if (previous != null || pet.attempts < 1) return null;
        byte[] secret = new byte[32];
        RANDOM.nextBytes(secret);
        String id = id(pet.owner, pet.id);
        String token = hex(secret);
        long expiry = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30) + TimeUnit.MINUTES.toMillis(1);
        String saved = id + token + ":" + expiry;
        config.setRSProfileConfiguration(GROUP, key(pet), saved);
        return saved.equals(receipt(pet)) ? new Request("share", id, token, pet.attempts) : null;
    }

    void forget(PetInfo pet, Request request)
    {
        String saved = receipt(pet);
        if (saved != null && saved.startsWith(request.id + request.token + ":"))
            config.unsetRSProfileConfiguration(GROUP, key(pet));
    }
}
