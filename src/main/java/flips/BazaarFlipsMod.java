package flips;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.LongArgumentType;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

public class BazaarFlipsMod implements ClientModInitializer {
	private static final String URL = "https://api.hypixel.net/v2/skyblock/bazaar";
	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

	@Override
	public void onInitializeClient() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
			ClientCommands.literal("flips")
				.executes(c -> fetch(c.getSource(), 10_000_000))
				.then(ClientCommands.argument("coins", LongArgumentType.longArg(1))
					.executes(c -> fetch(c.getSource(), LongArgumentType.getLong(c, "coins"))))));
	}

	private int fetch(FabricClientCommandSource source, long budget) {
		source.sendFeedback(Component.literal("Checking the Bazaar..."));
		HttpRequest request = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(15)).build();
		// Runs in the background so the game doesn't freeze.
		http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
			.thenApply(response -> {
				if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode());
				return best(response.body(), budget);
			})
			.whenComplete((flips, error) -> source.getClient().execute(() -> {
				if (error != null) {
					source.sendError(Component.literal("Couldn't load Bazaar prices: " + error.getMessage()));
				} else {
					show(source, flips, budget);
				}
			}));
		return 1;
	}

	private static List<Flip> best(String body, long budget) {
		List<Flip> flips = new ArrayList<>();
		JsonObject products = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("products");
		for (String id : products.keySet()) {
			JsonObject product = products.getAsJsonObject(id);
			// Hypixel's names are from the instant trader's side:
			// sell_summary holds buy orders, buy_summary holds sell offers.
			JsonArray buyOrders = product.getAsJsonArray("sell_summary");
			JsonArray sellOffers = product.getAsJsonArray("buy_summary");
			if (buyOrders.isEmpty() || sellOffers.isEmpty()) continue;
			JsonObject status = product.getAsJsonObject("quick_status");
			Flip flip = Flip.of(id,
				buyOrders.get(0).getAsJsonObject().get("pricePerUnit").getAsDouble(),
				sellOffers.get(0).getAsJsonObject().get("pricePerUnit").getAsDouble(),
				status.get("sellMovingWeek").getAsDouble(),
				status.get("buyMovingWeek").getAsDouble());
			if (flip != null && flip.score(budget) > 0) flips.add(flip);
		}
		flips.sort(Comparator.comparingDouble((Flip f) -> f.score(budget)).reversed());
		return flips.subList(0, Math.min(10, flips.size()));
	}

	private static void show(FabricClientCommandSource source, List<Flip> flips, long budget) {
		if (flips.isEmpty()) {
			source.sendFeedback(Component.literal("No flips found right now."));
			return;
		}
		source.sendFeedback(Component.literal(String.format("§6Top Bazaar flips for %,d coins", budget)));
		int rank = 1;
		for (Flip f : flips) {
			source.sendFeedback(Component.literal(String.format(
				"§e%d. %s §7buy %,.1f, sell %,.1f, §a+%,.1f each §7(~%,.0f/hr traded)",
				rank++, f.id(), f.buyAt(), f.sellAt(), f.profitEach(), f.perHour())));
		}
		source.sendFeedback(Component.literal("§7Check prices in the Bazaar before ordering."));
	}
}
