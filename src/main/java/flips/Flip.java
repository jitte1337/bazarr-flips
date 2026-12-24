package flips;

/** One possible flip. All the math lives here. */
public record Flip(String id, double buyAt, double sellAt, double profitEach, double perHour) {
	static final double TAX = 0.0125;          // default Bazaar tax
	static final double MIN_PER_HOUR = 100;    // skip slow items
	static final double MAX_MARGIN = 0.5;      // skip suspicious, likely manipulated prices

	/**
	 * topBuyOrder / lowSellOffer: best prices on the order book.
	 * instaSellWeek fills your buy order; instaBuyWeek fills your sell offer.
	 * Returns null if the item is not worth listing.
	 */
	static Flip of(String id, double topBuyOrder, double lowSellOffer, double instaSellWeek, double instaBuyWeek) {
		double buyAt = topBuyOrder + 0.1;
		double sellAt = lowSellOffer - 0.1;
		double profit = sellAt * (1 - TAX) - buyAt;
		double perHour = Math.min(instaSellWeek, instaBuyWeek) / 168.0;
		if (profit <= 0 || profit / buyAt > MAX_MARGIN || perHour < MIN_PER_HOUR) return null;
		return new Flip(id, buyAt, sellAt, profit, perHour);
	}

	/** Upper-bound coins per hour if you got every trade and had this many coins. */
	double score(double budget) {
		return profitEach * Math.min(perHour, Math.floor(budget / buyAt));
	}
}
