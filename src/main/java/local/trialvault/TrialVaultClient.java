package local.trialvault;

import java.lang.ref.WeakReference;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Автоклик по зловещему хранилищу.
 *
 * Клик делается, только если в руке зловещий ключ, вы смотрите на активное
 * зловещее хранилище и в нём показан TARGET (тяжёлое ядро).
 * Одно и то же хранилище повторно не кликается, пока показанный предмет не сменится.
 */
public final class TrialVaultClient implements ClientModInitializer {
	/** Какой показанный предмет нужен. Поменяйте здесь, если нужен другой. */
	public static final Item TARGET = Items.HEAVY_CORE;
	public static final Item KEY = Items.OMINOUS_TRIAL_KEY;

	private static final long PREVIEW_MAX_AGE_NANOS = 2_000_000_000L;

	private static final AtomicReference<Preview> PREVIEW = new AtomicReference<>();
	private static WeakReference<VaultBlockEntity> clicked = new WeakReference<>(null);

	private record Preview(WeakReference<IntegratedServer> server, ResourceKey<Level> dimension,
			UUID player, BlockPos pos, long time, ItemStack item) {
	}

	@Override
	public void onInitializeClient() {
		ClientTickEvents.END_CLIENT_TICK.register(TrialVaultClient::tick);

		// Запоминаем предмет, показанный в хранилище, в момент клика (только одиночная игра без LAN).
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (!world.isClientSide() || !player.getItemInHand(hand).is(KEY)) {
				return InteractionResult.PASS;
			}
			Minecraft mc = Minecraft.getInstance();
			IntegratedServer server = mc.getSingleplayerServer();
			BlockPos pos = hit.getBlockPos();
			if (server != null && !server.isPublished() && player == mc.player
					&& active(world.getBlockState(pos))
					&& world.getBlockEntity(pos) instanceof VaultBlockEntity vault) {
				PREVIEW.set(new Preview(new WeakReference<>(server), world.dimension(),
						player.getUUID(), pos.immutable(), System.nanoTime(),
						vault.getSharedData().getDisplayItem().copy()));
			}
			return InteractionResult.PASS;
		});
	}

	/** Активное зловещее хранилище. */
	public static boolean active(BlockState state) {
		return state.is(Blocks.VAULT)
				&& state.getValue(VaultBlock.OMINOUS)
				&& state.getValue(VaultBlock.STATE) == VaultState.ACTIVE;
	}

	/** Вызывается из миксина на серверном потоке. Возвращает EMPTY, если подмена не нужна. */
	public static ItemStack takePreview(ServerLevel level, BlockPos pos, Player player) {
		Preview p = PREVIEW.getAndSet(null);
		if (p != null
				&& p.server().get() == level.getServer()
				&& p.dimension().equals(level.dimension())
				&& p.player().equals(player.getUUID())
				&& p.pos().equals(pos)
				&& System.nanoTime() - p.time() <= PREVIEW_MAX_AGE_NANOS) {
			return p.item();
		}
		return ItemStack.EMPTY;
	}

	private static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		MultiPlayerGameMode gameMode = mc.gameMode;

		VaultBlockEntity last = clicked.get();
		if (last != null && (last.isRemoved() || last.getLevel() != level
				|| !last.getSharedData().getDisplayItem().is(TARGET))) {
			clicked.clear();
		}

		if (player == null || level == null || gameMode == null
				|| mc.gui.screen() != null || !mc.isWindowActive()
				|| !player.isAlive() || player.isSpectator()
				|| player.isUsingItem() || player.isShiftKeyDown()
				|| gameMode.isDestroying()) {
			return;
		}
		if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}

		InteractionHand hand = player.getMainHandItem().is(KEY) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		ItemStack held = player.getItemInHand(hand);
		if (!held.is(KEY) || player.getCooldowns().isOnCooldown(held)) {
			return;
		}

		BlockPos pos = hit.getBlockPos();
		if (!active(level.getBlockState(pos)) || !player.isWithinBlockInteractionRange(pos, 0.0)) {
			return;
		}
		if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)
				|| clicked.get() == vault
				|| !vault.getSharedData().getDisplayItem().is(TARGET)) {
			return;
		}

		clicked = new WeakReference<>(vault);
		if (gameMode.useItemOn(player, hand, hit).consumesAction()) {
			player.swing(hand);
		}
	}
}
