package dev.sited;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.NPC;

final class PetInfo
{
    private static final Map<Integer, Guide> GUIDES = new HashMap<>();

    static
    {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
            PetInfo.class.getResourceAsStream("pets.txt"), StandardCharsets.UTF_8)))
        {
            String line;
            while ((line = reader.readLine()) != null)
            {
                String[] fields = line.split("[|]", -1);
                Guide guide = new Guide(fields[1], fields[2]);
                for (String id : fields[0].split(","))
                    if (GUIDES.put(Integer.parseInt(id), guide) != null)
                        throw new IllegalArgumentException("Duplicate pet " + id);
            }
        }
        catch (IOException e)
        {
            throw new ExceptionInInitializerError(e);
        }
    }

    static final class Guide
    {
        final String method;
        final String odds;

        Guide(String method, String odds)
        {
            this.method = method;
            this.odds = odds;
        }
    }

    final int id;
    final String name;
    final String owner;
    final Guide guide;
    final NPC follower;
    final int attempts;
    final boolean own;

    PetInfo(int id, String name, String owner, NPC follower, int attempts, boolean own)
    {
        this.id = id;
        this.name = name;
        this.owner = owner;
        this.own = own;
        this.follower = follower;
        this.attempts = attempts;
        guide = GUIDES.getOrDefault(id, new Guide("See the pet's Wiki entry.", "Rate unconfirmed"));
    }

    static boolean known(int id) { return GUIDES.containsKey(id); }
}
