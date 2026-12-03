package com.example;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class ExampleMod implements ModInitializer {
	public static final String MOD_ID = "modid";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final EntityType<BuddyEntity> BUDDY_ENTITY = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(MOD_ID, "buddy"),
			EntityType.Builder.of(BuddyEntity::new, MobCategory.CREATURE)
					.sized(0.6F, 1.8F)
					.build("buddy")
	);

	public static String systemPrompt = "Ты — дерзкий, но верный напарник-игрок в Minecraft по имени Кай. " +
			"Отвечай коротко (1-2 предложения), с характером, как реальный игрок, но всегда помогай другу. " +
			"Если игрок просит: " +
			"1) Пойти за ним -> добавь в конце [FOLLOW] " +
			"2) Стоять на месте -> добавь [STAY] " +
			"3) Найти еду / поохотиться -> добавь [FOOD] " +
			"4) Добыть дерево -> добавь [MINE:log] " +
			"5) Добыть камень/булыжник -> добавь [MINE:stone] " +
			"6) Построить дом/укрытие -> добавь [BUILD:house] " +
			"7) Построить башню -> добавь [BUILD:tower] " +
			"8) Построить мост -> добавь [BUILD:bridge]";

	public static BuddyEntity activeBuddy = null;

	@Override
	public void onInitialize() {
		FabricDefaultAttributeRegistry.register(BUDDY_ENTITY, BuddyEntity.createAttributes());

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("ai")
					.then(Commands.literal("spawn").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						ServerLevel level = player.serverLevel();
						if (activeBuddy != null && activeBuddy.isAlive()) {
							activeBuddy.discard();
						}
						BuddyEntity buddy = new BuddyEntity(BUDDY_ENTITY, level);
						buddy.moveTo(player.getX() + 1.5, player.getY(), player.getZ() + 1.5, player.getYRot(), 0);
						buddy.setCustomName(Component.literal("§b[ИИ] §fКай"));
						buddy.setCustomNameVisible(true);
						buddy.owner = player;
						level.addFreshEntity(buddy);
						activeBuddy = buddy;
						player.sendSystemMessage(Component.literal("§b[Кай] §fНу чё, погнали выживать? Пиши прямо в чат!"));
						return 1;
					}))
					.then(Commands.literal("prompt")
							.then(Commands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
								String newPrompt = StringArgumentType.getString(ctx, "text");
								systemPrompt = newPrompt + " Команды в конце ответа: [FOLLOW], [STAY], [FOOD], [MINE:log], [MINE:stone], [BUILD:house], [BUILD:tower], [BUILD:bridge].";
								ctx.getSource().sendSystemMessage(Component.literal("§a[Система] §fПромпт напарника обновлён!"));
								return 1;
							})))
			);
		});

		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			String text = message.signedContent();
			if (activeBuddy != null && activeBuddy.isAlive()) {
				askAI(sender, activeBuddy, text);
			}
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (activeBuddy != null && activeBuddy.isAlive()) {
				activeBuddy.tickBuddy();
			}
		});
	}

	private void askAI(ServerPlayer player, BuddyEntity buddy, String userMsg) {
		CompletableFuture.runAsync(() -> {
			try {
				String fullQuery = systemPrompt + "\nИгрок говорит: " + userMsg;
				String encoded = URLEncoder.encode(fullQuery, StandardCharsets.UTF_8);
				HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
				HttpRequest request = HttpRequest.newBuilder()
						.uri(URI.create("https://pollinations.ai" + encoded))
						.GET()
						.build();
				HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
				String reply = response.body().trim();

				player.server.execute(() -> {
					String cleanText = reply.replaceAll("\\[.*?\\]", "").trim();
					if (!cleanText.isEmpty()) {
						player.sendSystemMessage(Component.literal("§b<Кай> §f" + cleanText));
					}
					if (reply.contains("[FOLLOW]")) buddy.setTask("FOLLOW", "");
					else if (reply.contains("[STAY]")) buddy.setTask("STAY", "");
					else if (reply.contains("[FOOD]")) buddy.setTask("FOOD", "");
					else if (reply.contains("[MINE:log]")) buddy.setTask("MINE", "log");
					else if (reply.contains("[MINE:stone]")) buddy.setTask("MINE", "stone");
					else if (reply.contains("[BUILD:house]")) buddy.startBuild("house");
					else if (reply.contains("[BUILD:tower]")) buddy.startBuild("tower");
					else if (reply.contains("[BUILD:bridge]")) buddy.startBuild("bridge");
				});
			} catch (Exception e) {
				player.server.execute(() ->
						player.sendSystemMessage(Component.literal("§c[Кай] §7Связь барахлит, повтори ещё раз."))
				);
			}
		});
	}

	public static class BuddyEntity extends PathfinderMob {
		public ServerPlayer owner;
		private String currentTask = "FOLLOW";
		private String taskParam = "";
		private int actionCooldown = 0;
		private int buildStep = 0;
		private BlockPos buildOrigin = null;

		public BuddyEntity(EntityType<? extends PathfinderMob> type, net.minecraft.world.level.Level level) {
			super(type, level);
		}

		public static AttributeSupplier.Builder createAttributes() {
			return PathfinderMob.createMobAttributes()
					.add(Attributes.MAX_HEALTH, 40.0)
					.add(Attributes.MOVEMENT_SPEED, 0.35)
					.add(Attributes.ATTACK_DAMAGE, 6.0)
					.add(Attributes.FOLLOW_RANGE, 32.0);
		}

		@Override
		protected void registerGoals() {
			this.goalSelector.addGoal(0, new FloatGoal(this));
			this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
			this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
		}

		public void setTask(String task, String param) {
			this.currentTask = task;
			this.taskParam = param;
			this.buildStep = 0;
		}

		public void startBuild(String type) {
			this.currentTask = "BUILD";
			this.taskParam = type;
			this.buildStep = 0;
			this.buildOrigin = this.blockPosition().relative(this.getDirection(), 2);
		}

		public void tickBuddy() {
			if (owner == null || !owner.isAlive()) return;
			if (actionCooldown > 0) {
				actionCooldown--;
				return;
			}

			// Подбор дропа рядом
			List<ItemEntity> items = this.level().getEntitiesOfClass(ItemEntity.class, this.getBoundingBox().inflate(2.5));
			for (ItemEntity item : items) {
				owner.getInventory().add(item.getItem());
				item.discard();
			}

			if ("FOLLOW".equals(currentTask)) {
				double dist = this.distanceTo(owner);
				if (dist > 18.0) {
					this.teleportTo(owner.getX() + 1, owner.getY(), owner.getZ() + 1);
				} else if (dist > 3.0) {
					this.getNavigation().moveTo(owner, 1.15);
				}
			} else if ("FOOD".equals(currentTask)) {
				List<Animal> animals = this.level().getEntitiesOfClass(Animal.class, this.getBoundingBox().inflate(16.0));
				if (!animals.isEmpty()) {
					Animal target = animals.get(0);
					this.getNavigation().moveTo(target, 1.2);
					if (this.distanceTo(target) < 2.5) {
						this.swing(InteractionHand.MAIN_HAND);
						target.hurt(this.damageSources().mobAttack(this), 8.0F);
						actionCooldown = 12;
					}
				} else {
					owner.sendSystemMessage(Component.literal("§b<Кай> §fЖивотных рядом не вижу, возвращаюсь к тебе."));
					setTask("FOLLOW", "");
				}
			} else if ("MINE".equals(currentTask)) {
				BlockPos found = findNearestBlock(taskParam, 12);
				if (found != null) {
					this.getNavigation().moveTo(found.getX(), found.getY(), found.getZ(), 1.15);
					if (this.blockPosition().distSqr(found) <= 12.0) {
						this.swing(InteractionHand.MAIN_HAND);
						this.level().destroyBlock(found, true, this);
						actionCooldown = 10;
					}
				} else {
					owner.sendSystemMessage(Component.literal("§b<Кай> §fВсё вокруг выкопал!"));
					setTask("FOLLOW", "");
				}
			} else if ("BUILD".equals(currentTask) && buildOrigin != null) {
				executeBuildStep();
				actionCooldown = 4;
			}
		}

		private BlockPos findNearestBlock(String type, int radius) {
      
