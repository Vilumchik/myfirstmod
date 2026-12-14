package vilum.firstmod.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import vilum.firstmod.Mymod;
import vilum.firstmod.block.entity.FormicariumBlockEntity;
import vilum.firstmod.colony.SquadMode;

public record FormicariumActionPayload(BlockPos pos, int action) implements CustomPacketPayload {
	public static final int ACTION_RECALL = 0;
	public static final int ACTION_DISPATCH_GATHER = 1;
	public static final int ACTION_DISPATCH_COMBAT = 2;
	public static final int ACTION_CLEAR_ZONE = 3;

	public static final Type<FormicariumActionPayload> TYPE = new Type<>(Mymod.id("formicarium_action"));

	public static final StreamCodec<RegistryFriendlyByteBuf, FormicariumActionPayload> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, FormicariumActionPayload::pos,
			ByteBufCodecs.VAR_INT, FormicariumActionPayload::action,
			FormicariumActionPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void registerServer() {
		PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				if (player.distanceToSqr(payload.pos().getX() + 0.5, payload.pos().getY() + 0.5, payload.pos().getZ() + 0.5) > 64.0) {
					return;
				}
				if (player.level() instanceof ServerLevel serverLevel
						&& serverLevel.getBlockEntity(payload.pos()) instanceof FormicariumBlockEntity formicarium) {
					switch (payload.action()) {
						case ACTION_RECALL -> formicarium.recallSquad(serverLevel, player);
						case ACTION_DISPATCH_GATHER -> formicarium.dispatchSquad(serverLevel, player, SquadMode.GATHER);
						case ACTION_DISPATCH_COMBAT -> formicarium.dispatchSquad(serverLevel, player, SquadMode.COMBAT);
						case ACTION_CLEAR_ZONE -> formicarium.clearWorkZone(serverLevel, player);
						default -> { }
					}
				}
			});
		});
	}
}
