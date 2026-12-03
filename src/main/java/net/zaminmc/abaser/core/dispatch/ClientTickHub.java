package net.zaminmc.abaser.core.dispatch;

import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Single ClientTickEvent listener (plan §3.2: one listener per Forge event,
 * ever). Participants are registered in a fixed order at init time and run
 * once each, on the END phase.
 */
public final class ClientTickHub {

    /** Anything that needs a per-tick call on the client thread. */
    public interface TickParticipant {
        void onClientTick();
    }

    private final List<TickParticipant> participants = new ArrayList<TickParticipant>();

    public void register(TickParticipant p) {
        participants.add(p);
    }

    public int participantCount() {
        return participants.size();
    }

    public List<TickParticipant> participants() {
        return Collections.unmodifiableList(participants);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (int i = 0; i < participants.size(); i++) {
            participants.get(i).onClientTick();
        }
    }
}
