package mopo.mopoDungeons.party;

import agent.agentLib.messages.Messages;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PartyManager {
    private final Map<UUID, Party> partyByMember = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> pendingInvites = new ConcurrentHashMap<>(); // target -> inviter

    public Party getParty(UUID playerId) {
        return partyByMember.get(playerId);
    }

    public Party createParty(Player leader) {
        Party existing = getParty(leader.getUniqueId());
        if (existing != null) return existing;
        Party party = new Party(leader.getUniqueId());
        partyByMember.put(leader.getUniqueId(), party);
        return party;
    }

    public boolean invite(Player inviter, Player target) {
        if (inviter.getUniqueId().equals(target.getUniqueId())) return false;
        Party party = getParty(inviter.getUniqueId());
        if (party == null) party = createParty(inviter);
        if (!party.isLeader(inviter.getUniqueId())) return false;
        if (partyByMember.containsKey(target.getUniqueId())) return false;
        pendingInvites.put(target.getUniqueId(), inviter.getUniqueId());
        return true;
    }

    public boolean acceptInvite(Player target, Player inviter) {
        UUID expectedInviter = pendingInvites.get(target.getUniqueId());
        if (expectedInviter == null || !expectedInviter.equals(inviter.getUniqueId())) {
            return false;
        }
        Party party = getParty(inviter.getUniqueId());
        if (party == null) return false;
        pendingInvites.remove(target.getUniqueId());
        leaveParty(target.getUniqueId());
        party.addMember(target.getUniqueId());
        partyByMember.put(target.getUniqueId(), party);
        broadcast(party, "<green>" + target.getName() + " <gray>joined the party.");
        return true;
    }

    public void leaveParty(UUID playerId) {
        pendingInvites.remove(playerId);
        Party party = partyByMember.remove(playerId);
        if (party == null) return;
        party.removeMember(playerId);
        if (party.size() == 0) return;
        Player left = Bukkit.getPlayer(playerId);
        String name = left != null ? left.getName() : "A member";
        broadcast(party, "<yellow>" + name + " <gray>left the party.");
    }

    public boolean kick(Player leader, UUID targetId) {
        Party party = getParty(leader.getUniqueId());
        if (party == null || !party.isLeader(leader.getUniqueId())) return false;
        if (!party.isMember(targetId) || leader.getUniqueId().equals(targetId)) return false;
        party.removeMember(targetId);
        partyByMember.remove(targetId);
        Player target = Bukkit.getPlayer(targetId);
        if (target != null) {
            Messages.send(target, "<red>You were kicked from the party.");
        }
        return true;
    }

    public boolean disband(Player leader) {
        Party party = getParty(leader.getUniqueId());
        if (party == null || !party.isLeader(leader.getUniqueId())) return false;
        broadcast(party, "<red>The party has been disbanded.");
        for (UUID member : party.getMembers()) {
            partyByMember.remove(member);
        }
        return true;
    }

    public void broadcast(Party party, String miniMessage) {
        for (UUID memberId : party.getMembers()) {
            Player member = Bukkit.getPlayer(memberId);
            if (member != null && member.isOnline()) {
                Messages.send(member, miniMessage);
            }
        }
    }

    public void handleQuit(UUID playerId) {
        pendingInvites.remove(playerId);
        leaveParty(playerId);
    }
}
