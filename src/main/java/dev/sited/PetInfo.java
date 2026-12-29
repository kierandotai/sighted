package dev.sited;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.runelite.api.NPC;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreResult;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;
import net.runelite.client.hiscore.Skill;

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
                Guide guide = new Guide(fields[1], fields[2], fields[3]);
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
        final HiscoreSkill[] scores;

        Guide(String method, String odds, String keys)
        {
            this.method = method;
            this.odds = odds;
            scores = keys.isEmpty() ? new HiscoreSkill[0] :
                Arrays.stream(keys.split(",")).map(HiscoreSkill::valueOf).toArray(HiscoreSkill[]::new);
        }
    }

    final int id;
    final String name;
    final String owner;
    final HiscoreEndpoint endpoint;
    final Guide guide;
    final NPC follower;
    final int attempts;

    PetInfo(int id, String name, String owner, HiscoreEndpoint endpoint)
    {
        this(id, name, owner, endpoint, null, 0);
    }

    PetInfo(int id, String name, String owner, HiscoreEndpoint endpoint, NPC follower, int attempts)
    {
        this.id = id;
        this.name = name;
        this.owner = owner;
        this.endpoint = endpoint;
        this.follower = follower;
        this.attempts = attempts;
        guide = GUIDES.getOrDefault(id, new Guide("See the pet's Wiki entry.", "Rate unconfirmed", ""));
    }

    static boolean known(int id) { return GUIDES.containsKey(id); }

    String currentScores(HiscoreResult result)
    {
        if (result == null) return "No public score found.";
        StringBuilder summary = new StringBuilder();
        for (HiscoreSkill key : guide.scores)
        {
            Skill score = result.getSkill(key);
            boolean xp = key.getType() == HiscoreSkillType.SKILL;
            long amount = score == null ? -1 : xp ? score.getExperience() : score.getLevel();
            if (summary.length() > 0) summary.append("\n");
            summary.append(key.getName()).append(" · ");
            if (amount < 0) summary.append("Unranked");
            else summary.append(String.format(Locale.US, "%,d", amount)).append(xp ? " XP" : "");
        }
        return summary.toString();
    }
}
