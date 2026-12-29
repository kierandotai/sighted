package dev.sited;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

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
                String[] forms = fields[0].split(",");
                Guide guide = new Guide(fields[1], fields[2]);
                for (String id : forms)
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
    final Guide guide;

    PetInfo(int id, String name)
    {
        this.id = id;
        this.name = name;
        guide = GUIDES.getOrDefault(id, new Guide("See the pet's Wiki entry.", "Rate unconfirmed"));
    }

    static boolean known(int id) { return GUIDES.containsKey(id); }
}
