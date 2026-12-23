package agent.agentLib.tabComplete;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class TabComplete {

    public static List<String> correctTabComplete(List<String> list, String arg) {
        List<String> tr = new ArrayList<>();
        for (String s : list) {
            if (s.toLowerCase().startsWith(arg.toLowerCase())) {
                tr.add(s);
            }
        }
        return tr;
    }

    public static List<String> correctTabComplete(String arg, List<String> list) {
        return correctTabComplete(list, arg);
    }

    public static List<String> correctTabComplete(String arg, String... completions) {
        return correctTabComplete(arg, Arrays.stream(completions).toList());
    }

    public static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder, Iterable<String> candidates) {
        String remaining = builder.getRemainingLowerCase();
        for (String candidate : candidates) {
            if (candidate != null && candidate.toLowerCase().startsWith(remaining)) {
                builder.suggest(candidate);
            }
        }
        return builder.buildFuture();
    }

    public static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder, String... candidates) {
        return suggest(builder, Arrays.asList(candidates));
    }
}
