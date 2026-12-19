package local.trialvault.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import local.trialvault.TrialVaultClient;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultConfig;
import net.minecraft.world.level.block.entity.vault.VaultServerData;
import net.minecraft.world.level.block.entity.vault.VaultSharedData;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Только одиночная игра (встроенный сервер, не открытый в LAN):
 * в список выдаваемых предметов подставляется тот, что был показан в хранилище.
 */
@Mixin(VaultBlockEntity.Server.class)
abstract class VaultRewardMixin {
	@ModifyExpressionValue(
		method = "tryInsertKey",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/entity/vault/VaultBlockEntity$Server;resolveItemsToEject(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/block/entity/vault/VaultConfig;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemInstance;)Ljava/util/List;"
		)
	)
	private static List<ItemStack> tvc$previewFirst(List<ItemStack> original, ServerLevel level, BlockPos pos,
			BlockState state, VaultConfig config, VaultServerData data, VaultSharedData shared,
			Player player, ItemStack key) {
		if (original.isEmpty() || !TrialVaultClient.active(state) || !key.is(TrialVaultClient.KEY)) {
			return original;
		}
		MinecraftServer server = level.getServer();
		if (!(server instanceof IntegratedServer integrated) || integrated.isPublished()) {
			return original;
		}
		ItemStack preview = TrialVaultClient.takePreview(level, pos, player);
		if (preview.isEmpty()) {
			return original;
		}
		List<ItemStack> result = new ArrayList<>(original);
		for (int i = 0; i < result.size(); i++) {
			if (ItemStack.isSameItemSameComponents(result.get(i), preview)) {
				result.remove(i);
				break;
			}
		}
		result.add(preview);
		return result;
	}
}
