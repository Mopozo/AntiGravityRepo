package mopo.mopoDungeons.party;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public class Party {
    private UUID leader;
    private final Set<UUID> members = new LinkedHashSet<>();

    public Party(UUID leader) {
        this.leader = leader;
        this.members.add(leader);
    }

    public UUID getLeader() { return leader; }
    public void setLeader(UUID leader) { this.leader = leader; }

    public Set<UUID> getMembers() { return Collections.unmodifiableSet(members); }
    public int size() { return members.size(); }

    public boolean isMember(UUID uuid) { return members.contains(uuid); }
    public boolean isLeader(UUID uuid) { return leader.equals(uuid); }

    public void addMember(UUID uuid) { members.add(uuid); }

    public void removeMember(UUID uuid) {
        members.remove(uuid);
        if (leader.equals(uuid) && !members.isEmpty()) {
            leader = members.iterator().next();
        }
    }
}
