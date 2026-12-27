package gtnhqol.ae2qol.mixin;

import appeng.api.networking.energy.IEnergySource;
import appeng.api.storage.MEStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The server side of an open ME terminal: the network it reads and the power it pays with. */
@Pseudo
@Mixin(targets = "appeng.menu.me.common.MEStorageMenu", remap = false)
public interface MEStorageMenuAccessor {

    @Accessor("storage")
    MEStorage ae2qol$storage();

    //#if 1.20.1
    @Accessor("powerSource")
    //#else
    @Accessor("energySource")
    //#endif
    IEnergySource ae2qol$energy();

    /** False when a wireless terminal is out of range or the grid is off. */
    @Invoker("canInteractWithGrid")
    boolean ae2qol$canInteractWithGrid();
}
