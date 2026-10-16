package com.ledgerly.app.domain.icons

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.ledgerly.app.R

/**
 * A curated, fully local icon catalog built on vendored Phosphor duotone icons (MIT).
 * Icon identifiers are stored as strings in the database; keys are stable forever, so
 * existing rows keep working when the artwork changes.
 */
data class IconDef(val key: String, @DrawableRes val res: Int, val label: String)

object IconCatalog {

    private fun def(key: String, @DrawableRes res: Int, label: String) = IconDef(key, res, label)

    // Expense category icons (original keys first; these are stored in user databases)
    val FOOD = def("food", R.drawable.ph_fork_knife_duotone, "Food")
    val GROCERY = def("grocery", R.drawable.ph_basket_duotone, "Groceries")
    val TRANSPORT = def("transport", R.drawable.ph_bus_duotone, "Transport")
    val FUEL = def("fuel", R.drawable.ph_gas_pump_duotone, "Fuel")
    val SHOPPING = def("shopping", R.drawable.ph_shopping_bag_duotone, "Shopping")
    val BILLS = def("bills", R.drawable.ph_receipt_duotone, "Bills")
    val RENT = def("rent", R.drawable.ph_house_line_duotone, "Rent")
    val ENTERTAINMENT = def("entertainment", R.drawable.ph_film_slate_duotone, "Entertainment")
    val HEALTH = def("health", R.drawable.ph_heartbeat_duotone, "Health")
    val EDUCATION = def("education", R.drawable.ph_graduation_cap_duotone, "Education")
    val TRAVEL = def("travel", R.drawable.ph_airplane_duotone, "Travel")
    val SUBSCRIPTIONS = def("subscriptions", R.drawable.ph_arrows_clockwise_duotone, "Subscriptions")
    val ELECTRONICS = def("electronics", R.drawable.ph_laptop_duotone, "Electronics")
    val CLOTHING = def("clothing", R.drawable.ph_t_shirt_duotone, "Clothing")
    val GIFTS = def("gifts", R.drawable.ph_gift_duotone, "Gifts")
    val OTHER = def("other", R.drawable.ph_shapes_duotone, "Other")

    // Income category icons
    val SALARY = def("salary", R.drawable.ph_money_duotone, "Salary")
    val FREELANCE = def("freelance", R.drawable.ph_briefcase_duotone, "Freelance")
    val BUSINESS = def("business", R.drawable.ph_storefront_duotone, "Business")
    val INVESTMENT = def("investment", R.drawable.ph_chart_line_up_duotone, "Investment")
    val REFUND = def("refund", R.drawable.ph_arrow_u_up_left_duotone, "Refund")

    // Profile avatar keys (legacy; kept so old backups resolve)
    val AV_WALLET = def("avatar_wallet", R.drawable.ph_wallet_duotone, "Wallet")

    private val EXTRA: List<IconDef> = listOf(
        def("car", R.drawable.ph_car_profile_duotone, "Car"),
        def("taxi", R.drawable.ph_taxi_duotone, "Taxi"),
        def("train", R.drawable.ph_train_duotone, "Train"),
        def("motorcycle", R.drawable.ph_motorcycle_duotone, "Motorbike"),
        def("bicycle", R.drawable.ph_bicycle_duotone, "Bicycle"),
        def("home", R.drawable.ph_house_duotone, "Home"),
        def("buildings", R.drawable.ph_buildings_duotone, "Property"),
        def("electricity", R.drawable.ph_lightning_duotone, "Electricity"),
        def("water", R.drawable.ph_drop_duotone, "Water"),
        def("gas", R.drawable.ph_flame_duotone, "Gas"),
        def("internet", R.drawable.ph_wifi_high_duotone, "Internet"),
        def("phone", R.drawable.ph_device_mobile_duotone, "Phone"),
        def("tv", R.drawable.ph_television_duotone, "TV"),
        def("streaming", R.drawable.ph_youtube_logo_duotone, "Streaming"),
        def("music", R.drawable.ph_music_notes_duotone, "Music"),
        def("games", R.drawable.ph_game_controller_duotone, "Games"),
        def("movies", R.drawable.ph_popcorn_duotone, "Movies"),
        def("tickets", R.drawable.ph_ticket_duotone, "Tickets"),
        def("coffee", R.drawable.ph_coffee_duotone, "Coffee"),
        def("dining", R.drawable.ph_hamburger_duotone, "Fast food"),
        def("pizza", R.drawable.ph_pizza_duotone, "Pizza"),
        def("drinks", R.drawable.ph_beer_stein_duotone, "Drinks"),
        def("cake", R.drawable.ph_cake_duotone, "Treats"),
        def("cart", R.drawable.ph_shopping_cart_duotone, "Supermarket"),
        def("medicine", R.drawable.ph_pill_duotone, "Medicine"),
        def("doctor", R.drawable.ph_first_aid_kit_duotone, "Doctor"),
        def("dental", R.drawable.ph_tooth_duotone, "Dental"),
        def("vaccine", R.drawable.ph_syringe_duotone, "Vaccine"),
        def("eyecare", R.drawable.ph_eyeglasses_duotone, "Eyecare"),
        def("fitness", R.drawable.ph_barbell_duotone, "Fitness"),
        def("sports", R.drawable.ph_person_simple_run_duotone, "Sports"),
        def("beauty", R.drawable.ph_sparkle_duotone, "Beauty"),
        def("haircut", R.drawable.ph_scissors_duotone, "Haircut"),
        def("dress", R.drawable.ph_dress_duotone, "Fashion"),
        def("shoes", R.drawable.ph_sneaker_duotone, "Shoes"),
        def("laundry", R.drawable.ph_washing_machine_duotone, "Laundry"),
        def("cleaning", R.drawable.ph_broom_duotone, "Cleaning"),
        def("furniture", R.drawable.ph_couch_duotone, "Furniture"),
        def("hotel", R.drawable.ph_bed_duotone, "Hotel"),
        def("luggage", R.drawable.ph_suitcase_duotone, "Trips"),
        def("books", R.drawable.ph_books_duotone, "Books"),
        def("course", R.drawable.ph_book_open_duotone, "Courses"),
        def("news", R.drawable.ph_newspaper_duotone, "News"),
        def("office", R.drawable.ph_desk_duotone, "Office"),
        def("work", R.drawable.ph_briefcase_duotone, "Work"),
        def("computer", R.drawable.ph_desktop_duotone, "Computer"),
        def("cloud", R.drawable.ph_cloud_duotone, "Cloud"),
        def("pets", R.drawable.ph_paw_print_duotone, "Pets"),
        def("dog", R.drawable.ph_dog_duotone, "Dog"),
        def("cat", R.drawable.ph_cat_duotone, "Cat"),
        def("baby", R.drawable.ph_baby_duotone, "Baby"),
        def("family", R.drawable.ph_users_three_duotone, "Family"),
        def("social", R.drawable.ph_users_duotone, "Social"),
        def("personal", R.drawable.ph_user_duotone, "Personal"),
        def("donation", R.drawable.ph_hand_heart_duotone, "Donations"),
        def("mosque", R.drawable.ph_mosque_duotone, "Mosque"),
        def("church", R.drawable.ph_church_duotone, "Church"),
        def("garden", R.drawable.ph_plant_duotone, "Garden"),
        def("flowers", R.drawable.ph_flower_duotone, "Flowers"),
        def("repairs", R.drawable.ph_wrench_duotone, "Repairs"),
        def("tools", R.drawable.ph_toolbox_duotone, "Tools"),
        def("insurance", R.drawable.ph_shield_duotone, "Insurance"),
        def("tax", R.drawable.ph_scales_duotone, "Taxes"),
        def("loan", R.drawable.ph_hand_coins_duotone, "Loans"),
        def("savings", R.drawable.ph_piggy_bank_duotone, "Savings"),
        def("bank", R.drawable.ph_bank_duotone, "Bank"),
        def("card", R.drawable.ph_credit_card_duotone, "Card"),
        def("cash", R.drawable.ph_wallet_duotone, "Cash"),
        def("coins", R.drawable.ph_coins_duotone, "Coins"),
        def("interest", R.drawable.ph_percent_duotone, "Interest"),
        def("trend", R.drawable.ph_trend_up_duotone, "Returns"),
        def("handshake", R.drawable.ph_handshake_duotone, "Deals"),
        def("parcel", R.drawable.ph_package_duotone, "Parcels"),
        def("delivery", R.drawable.ph_truck_duotone, "Delivery"),
        def("mail", R.drawable.ph_envelope_duotone, "Post"),
        def("smoking", R.drawable.ph_cigarette_duotone, "Smoking"),
        def("adjustment", R.drawable.ph_calculator_duotone, "Adjustment"),
        def("idea", R.drawable.ph_lightbulb_duotone, "Ideas"),
        def("location", R.drawable.ph_map_pin_duotone, "Places"),
        def("umbrella", R.drawable.ph_umbrella_duotone, "Rainy day"),
        def("question", R.drawable.ph_question_duotone, "Unknown"),
    )

    val ALL: List<IconDef> = listOf(
        FOOD, GROCERY, TRANSPORT, FUEL, SHOPPING, BILLS, RENT, ENTERTAINMENT, HEALTH,
        EDUCATION, TRAVEL, SUBSCRIPTIONS, ELECTRONICS, CLOTHING, GIFTS, OTHER,
        SALARY, FREELANCE, BUSINESS, INVESTMENT, REFUND,
    ) + EXTRA

    val CATEGORY_PICKER: List<IconDef> = ALL

    val EXPENSE_DEFAULT_KEYS: List<String> = listOf(
        FOOD.key, GROCERY.key, TRANSPORT.key, FUEL.key, SHOPPING.key, BILLS.key,
        RENT.key, ENTERTAINMENT.key, HEALTH.key, EDUCATION.key, TRAVEL.key,
        SUBSCRIPTIONS.key, ELECTRONICS.key, CLOTHING.key, GIFTS.key, OTHER.key,
    )

    val INCOME_DEFAULT_KEYS: List<String> = listOf(
        SALARY.key, FREELANCE.key, BUSINESS.key, INVESTMENT.key, GIFTS.key, REFUND.key, OTHER.key,
    )

    private val byKeyMap: Map<String, IconDef> = (ALL + AV_WALLET).associateBy { it.key }

    fun byKey(key: String?): IconDef = byKeyMap[key] ?: OTHER

    @Composable
    fun vector(key: String?): ImageVector = ImageVector.vectorResource(byKey(key).res)

    /**
     * Icon for a category. Categories still on the generic "other" icon get one suggested from
     * their name at render time, so nothing in the database is rewritten.
     */
    @Composable
    fun vectorFor(key: String?, name: String?): ImageVector =
        ImageVector.vectorResource(resolve(key, name).res)

    fun resolve(key: String?, name: String?): IconDef {
        val def = byKey(key)
        if (def.key != OTHER.key || name == null) return def
        return suggest(name) ?: def
    }

    fun label(key: String?): String = byKey(key).label

    private val KEYWORDS: List<Pair<List<String>, String>> = listOf(
        listOf("transport", "commute", "uber", "careem", "ride") to TRANSPORT.key,
        listOf("taxi", "cab") to "taxi",
        listOf("car", "vehicle", "auto") to "car",
        listOf("bike", "motor") to "motorcycle",
        listOf("pet", "vet") to "pets",
        listOf("dog") to "dog",
        listOf("cat") to "cat",
        listOf("phone", "mobile", "sim", "recharge", "load") to "phone",
        listOf("internet", "wifi", "broadband") to "internet",
        listOf("electric", "power", "light bill") to "electricity",
        listOf("water") to "water",
        listOf("gas") to "gas",
        listOf("office", "desk") to "office",
        listOf("work", "job") to "work",
        listOf("home", "house", "household") to "home",
        listOf("donat", "charity", "zakat", "sadqa", "sadaqah", "khairat") to "donation",
        listOf("social", "friend", "party", "outing") to "social",
        listOf("family", "kids", "children", "parents") to "family",
        listOf("baby") to "baby",
        listOf("coffee", "cafe", "tea", "chai") to "coffee",
        listOf("drink") to "drinks",
        listOf("restaurant", "dining", "eat") to "dining",
        listOf("medic", "pharma") to "medicine",
        listOf("doctor", "hospital", "clinic") to "doctor",
        listOf("dentist", "dental") to "dental",
        listOf("gym", "fitness") to "fitness",
        listOf("sport") to "sports",
        listOf("beauty", "salon", "cosmetic") to "beauty",
        listOf("hair", "barber") to "haircut",
        listOf("laundry") to "laundry",
        listOf("clean", "maid") to "cleaning",
        listOf("furniture") to "furniture",
        listOf("book") to "books",
        listOf("course", "tuition", "school", "university") to "course",
        listOf("insur") to "insurance",
        listOf("tax") to "tax",
        listOf("loan", "debt", "borrow", "lend") to "loan",
        listOf("saving") to "savings",
        listOf("bank") to "bank",
        listOf("card") to "card",
        listOf("cash", "atm", "withdraw") to "cash",
        listOf("interest", "profit", "dividend") to "interest",
        listOf("repair", "maintenance", "mechanic") to "repairs",
        listOf("parcel", "courier", "delivery") to "parcel",
        listOf("smok", "cigar") to "smoking",
        listOf("miscalc", "adjust", "correction", "reconcil") to "adjustment",
        listOf("game") to "games",
        listOf("music", "spotify") to "music",
        listOf("netflix", "youtube", "stream") to "streaming",
        listOf("movie", "cinema") to "movies",
        listOf("hotel", "stay") to "hotel",
        listOf("trip", "holiday", "vacation") to "luggage",
        listOf("garden", "plant") to "garden",
        listOf("mosque", "masjid") to "mosque",
        listOf("church") to "church",
        listOf("salary", "pay", "wage") to SALARY.key,
        listOf("severance", "bonus") to "coins",
        listOf("rent") to RENT.key,
    )

    fun suggest(name: String): IconDef? {
        val n = name.lowercase()
        // Whole-word or prefix matches only, so "Car" doesn't match "Cardiology" before "card" rules.
        val words = n.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        for ((keys, key) in KEYWORDS) {
            if (keys.any { k -> words.any { w -> w == k || w.startsWith(k) } || (k.contains(' ') && n.contains(k)) }) {
                return byKeyMap[key]
            }
        }
        return null
    }
}
