package com.example;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

public class ExampleModClient implements ClientModInitializer {
	private static ResourceLocation customSkin = null;

	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(ExampleMod.BUDDY_ENTITY, context ->
				new MobRenderer<ExampleMod.BuddyEntity, PlayerModel<ExampleMod.BuddyEntity>>(
						context,
						new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false),
						0.5F
				) {
					@Override
					public ResourceLocation getTextureLocation(ExampleMod.BuddyEntity entity) {
						if (customSkin == null) {
							customSkin = generateCoolSkin();
						}
						return customSkin;
					}
				}
		);
	}

	private static ResourceLocation generateCoolSkin() {
		NativeImage img = new NativeImage(64, 64, true);
		// Заполняем прозрачностью
		for (int x = 0; x < 64; x++) {
			for (int y = 0; y < 64; y++) img.setPixelRGBA(x, y, 0x00000000);
		}
		int skinColor = 0xFF9EBAE0;     // Светлая кожа
		int hairColor = 0xFF1A1412;     // Тёмные волосы / капюшон
		int hoodieColor = 0xFF221E26;   // Тёмно-графитовое худи
		int neonCyan = 0xFFFFE500;      // Ярко-бирюзовый акцент (ABGR формат)
		int pantsColor = 0xFF2B221D;    // Тёмные джинсы

		// Голова (8x8x8)
		fillRect(img, 8, 8, 8, 8, skinColor);   // Лицо
		fillRect(img, 0, 8, 8, 8, hairColor);   // Право
		fillRect(img, 16, 8, 8, 8, hairColor);  // Лево
		fillRect(img, 24, 8, 8, 8, hairColor);  // Затылок
		fillRect(img, 8, 0, 8, 8, hairColor);   // Макушка
		fillRect(img, 16, 0, 8, 8, skinColor);  // Низ
		// Чёлка и светящиеся бирюзовые глаза
		fillRect(img, 8, 8, 8, 2, hairColor);
		img.setPixelRGBA(9, 11, neonCyan);
		img.setPixelRGBA(10, 11, 0xFFFFFFFF);
		img.setPixelRGBA(13, 11, 0xFFFFFFFF);
		img.setPixelRGBA(14, 11, neonCyan);

		// Тело (худи с бирюзовой полосой)
		fillRect(img, 16, 20, 24, 12, hoodieColor);
		fillRect(img, 20, 16, 16, 4, hoodieColor);
		fillRect(img, 23, 21, 2, 10, neonCyan);

		// Правая рука (худи + кисть)
		fillRect(img, 40, 20, 16, 9, hoodieColor);
		fillRect(img, 40, 29, 16, 3, skinColor);
		fillRect(img, 44, 16, 8, 4, hoodieColor);

		// Левая рука
		fillRect(img, 32, 52, 16, 9, hoodieColor);
		fillRect(img, 32, 61, 16, 3, skinColor);
		fillRect(img, 36, 48, 8, 4, hoodieColor);

		// Правая нога (джинсы + кроссовки с неоном)
		fillRect(img, 0, 20, 16, 10, pantsColor);
		fillRect(img, 0, 30, 16, 2, neonCyan);
		fillRect(img, 4, 16, 8, 4, pantsColor);

		// Левая нога
		fillRect(img, 16, 52, 16, 10, pantsColor);
		fillRect(img, 16, 62, 16, 2, neonCyan);
		fillRect(img, 20, 48, 8, 4, pantsColor);

		DynamicTexture texture = new DynamicTexture(img);
		return Minecraft.getInstance().getTextureManager().register("buddy_custom_skin", texture);
	}

	private static void fillRect(NativeImage img, int x0, int y0, int w, int h, int color) {
		for (int x = x0; x < x0 + w; x++) {
			for (int y = y0; y < y0 + h; y++) {
				img.setPixelRGBA(x, y, color);
			}
		}
	}
}
