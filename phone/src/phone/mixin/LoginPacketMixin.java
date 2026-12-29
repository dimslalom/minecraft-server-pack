package phone.mixin;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundRenameItemPacket;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import phone.Login;
import xyz.nikitacartes.easyauth.event.AuthEventHandler;

/** EasyAuth drops every tap before login. The phone's login page needs its own taps and typing. */
@Mixin(value = AuthEventHandler.class, remap = false)
public abstract class LoginPacketMixin {
    @Inject(method = "isAllowedPacket", at = @At("HEAD"), cancellable = true)
    private static void phone$login(ServerPlayer player, Packet<?> packet, CallbackInfoReturnable<Boolean> cir) {
        boolean ours = switch (packet) {
            case ServerboundContainerClickPacket p -> Login.isOpen(player, p.containerId());
            case ServerboundContainerClosePacket p -> Login.isOpen(player, p.getContainerId());
            case ServerboundRenameItemPacket p -> Login.isOpen(player);
            default -> false;
        };
        if (ours) cir.setReturnValue(true);
    }
}
