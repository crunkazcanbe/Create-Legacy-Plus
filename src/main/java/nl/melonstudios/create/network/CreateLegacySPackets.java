package nl.melonstudios.create.network;

import nl.melonstudios.create.network.spacket.SPacketScrollInteraction;

public class CreateLegacySPackets {
    public static final nl.melonstudios.create.network.spacket.SPacketLinkedController LINKED_CONTROLLER = new nl.melonstudios.create.network.spacket.SPacketLinkedController();
    public static final nl.melonstudios.create.network.spacket.SPacketSequencerConfig SEQUENCER_CONFIG = new nl.melonstudios.create.network.spacket.SPacketSequencerConfig();
    public static final nl.melonstudios.create.network.spacket.SPacketScheduleEdit SCHEDULE_EDIT = new nl.melonstudios.create.network.spacket.SPacketScheduleEdit();
    public static final nl.melonstudios.create.network.spacket.SPacketTrainControl TRAIN_CONTROL = new nl.melonstudios.create.network.spacket.SPacketTrainControl();
    public static final nl.melonstudios.create.network.spacket.SPacketStockOrder STOCK_ORDER = new nl.melonstudios.create.network.spacket.SPacketStockOrder();
    public static final SPacketScrollInteraction SCROLL_INTERACTION = new SPacketScrollInteraction();
    public static final nl.melonstudios.create.network.spacket.SPacketThresholdSwitch THRESHOLD_SWITCH = new nl.melonstudios.create.network.spacket.SPacketThresholdSwitch();
    public static final nl.melonstudios.create.schematics.SPacketSchematic SCHEMATIC = new nl.melonstudios.create.schematics.SPacketSchematic();
}
