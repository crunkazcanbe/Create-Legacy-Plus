package nl.melonstudios.create.kinetics;

import nl.melonstudios.create.tileentity.TileEntityKinetic;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class KineticNetwork {
    public Long networkID = null;
    public boolean initialized = false;

    public Map<TileEntityKinetic, Float> members = new HashMap<>();
    public Map<TileEntityKinetic, Float> sources = new HashMap<>();

    private float capacity, stress;
    private float unloadedCapacity, unloadedStress;
    private int unloadedMembers;

    /**
     * Loads from outside the network (add-ons): SU drawn by a block that reads this network without being a member
     * (a differential's input side). Keyed by the owner's position; the owner refreshes it, stale ones (60+ ticks old) drop.
     */
    public final Map<Long, Float> external = new HashMap<>();
    private final Map<Long, Long> externalStamp = new HashMap<>();

    /** add-ons: put / refresh an outside load (SU) on this network; 0 removes it */
    public void setExternalLoad(long owner, float su, long now) {
        Float old = this.external.get(owner);
        if (su <= 0) { if (old != null) { this.external.remove(owner); this.externalStamp.remove(owner); this.updateStress(); } return; }
        this.external.put(owner, su);
        this.externalStamp.put(owner, now);
        if (old == null || old != su) this.updateStress();
    }

    public KineticNetwork() {

    }

    public void initFromTE(float capacity, float stress, int members) {
        this.unloadedCapacity = capacity;
        this.unloadedStress = stress;
        this.unloadedMembers = members;
        this.initialized = true;
        this.updateStress();
        this.updateCapacity();
    }

    public void addSilently(TileEntityKinetic te, float lastCapacity, float lastStress) {
        if (this.members.containsKey(te)) return;
        if (te.isSource()) {
            this.unloadedCapacity -= lastCapacity * Math.abs(te.getGeneratedSpeed());
            this.sources.put(te, te.calculateCapacity());
        }

        this.unloadedStress -= lastStress * Math.abs(te.getTheoreticalSpeed());
        this.members.put(te, te.calculateImpact());

        this.unloadedMembers--;
        if (this.unloadedMembers < 0) this.unloadedMembers = 0;
        if (this.unloadedCapacity < 0) this.unloadedCapacity = 0;
        if (this.unloadedStress < 0) this.unloadedStress = 0;
    }

    public void add(TileEntityKinetic te) {
        if (this.members.containsKey(te)) return;
        if (te.isSource()) this.sources.put(te, te.calculateCapacity());
        this.members.put(te, te.calculateImpact());
        this.updateFromNetwork(te);
        te.networkDirty = true;
    }

    public void updateCapacityFor(TileEntityKinetic te, float capacity) {
        this.sources.put(te, capacity);
        this.updateCapacity();
    }
    public void updateImpactFor(TileEntityKinetic te, float stress) {
        this.members.put(te, stress);
        this.updateStress();
    }

    public void remove(TileEntityKinetic te) {
        if (!this.members.containsKey(te)) return;
        if (te.isSource()) this.sources.remove(te);
        this.members.remove(te);
        te.updateFromNetwork(0, 0, 0);

        if (this.members.isEmpty()) {
            KNManager.NETWORK_MAP.get(te.getWorld()).remove(this.networkID);
            return;
        }

        this.members.keySet()
                .stream()
                .findFirst()
                .map(member -> member.networkDirty = true);
    }

    public void sync() {
        this.members.keySet().forEach(this::updateFromNetwork);
    }
    private void updateFromNetwork(TileEntityKinetic te) {
        te.updateFromNetwork(this.capacity, this.stress, this.getSize());
    }

    public void updateCapacity() {
        float newCapacity = this.calculateCapacity();
        if (this.capacity != newCapacity) {
            this.capacity = newCapacity;
            this.sync();
        }
    }
    public void updateStress() {
        float newStress = this.calculateImpact();
        if (this.stress != newStress) {
            this.stress = newStress;
            this.sync();
        }
    }

    public void updateNetwork() {
        float newCapacity = this.calculateCapacity();
        float newStress = this.calculateImpact();
        if (this.capacity != newCapacity || this.stress != newStress) {
            this.capacity = newCapacity;
            this.stress = newStress;
            this.sync();
        }
    }

    public float calculateCapacity() {
        float presentCapacity = 0;
        for (Iterator<TileEntityKinetic> iterator = sources.keySet()
                .iterator(); iterator.hasNext();) {
            TileEntityKinetic te = iterator.next();
            if (te.getWorld()
                    .getTileEntity(te.getPos()) != te) {
                iterator.remove();
                continue;
            }
            presentCapacity += this.getActualCapacityOf(te);
        }
        return presentCapacity + unloadedCapacity;
    }

    public float calculateImpact() {
        float presentStress = 0;
        for (Iterator<TileEntityKinetic> iterator = members.keySet()
                .iterator(); iterator.hasNext();) {
            TileEntityKinetic te = iterator.next();
            if (te.getWorld()
                    .getTileEntity(te.getPos()) != te) {
                iterator.remove();
                continue;
            }
            presentStress += this.getActualStressOf(te);
        }
        float ext = 0;
        long now = this.members.isEmpty() ? Long.MIN_VALUE : this.members.keySet().iterator().next().getWorld().getTotalWorldTime();
        for (Iterator<Map.Entry<Long, Float>> it = this.external.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Float> e = it.next();
            Long t = this.externalStamp.get(e.getKey());
            if (now != Long.MIN_VALUE && (t == null || now - t > 60)) { it.remove(); this.externalStamp.remove(e.getKey()); continue; }
            ext += e.getValue();
        }
        return presentStress + unloadedStress + ext;
    }

    public float getActualCapacityOf(TileEntityKinetic te) {
        return this.sources.get(te) * Math.abs(te.getGeneratedSpeed());
    }
    public float getActualStressOf(TileEntityKinetic te) {
        return this.members.get(te) * Math.abs(te.getTheoreticalSpeed());
    }

    public int getSize() {
        return this.unloadedMembers + this.members.size();
    }
}
