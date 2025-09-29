package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class AppCategoryType {
    PRODUCTIVITY,
    SOCIAL_MEDIA,
    ENTERTAINMENT,
    COMMUNICATION,
    EDUCATION,
    HEALTH_FITNESS,
    SHOPPING,
    FINANCE,
    NEWS,
    GAMES,
    UTILITIES,
    PHOTOGRAPHY,
    MUSIC,
    TRAVEL,
    FOOD_DRINK,
    BUSINESS,
    LIFESTYLE,
    SPORTS,
    UNCATEGORIZED
}

@Entity(tableName = "app_categories")
data class AppCategory(
    @PrimaryKey val packageName: String,
    val appName: String,
    val category: AppCategoryType,
    val isProductive: Boolean = false, // Distinguishes productive vs non-productive apps
    val customName: String? = null, // User-defined name override
    val isTracked: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)


// Predefined app categories mapping
object AppCategoryMapper {
    private val categoryMap = mapOf(
        // Social Media
        "com.facebook.katana" to Pair("Facebook", AppCategoryType.SOCIAL_MEDIA),
        "com.instagram.android" to Pair("Instagram", AppCategoryType.SOCIAL_MEDIA),
        "com.twitter.android" to Pair("Twitter", AppCategoryType.SOCIAL_MEDIA),
        "com.snapchat.android" to Pair("Snapchat", AppCategoryType.SOCIAL_MEDIA),
        "com.linkedin.android" to Pair("LinkedIn", AppCategoryType.SOCIAL_MEDIA),
        "com.zhiliaoapp.musically" to Pair("TikTok", AppCategoryType.SOCIAL_MEDIA),
        "com.reddit.frontpage" to Pair("Reddit", AppCategoryType.SOCIAL_MEDIA),
        "com.pinterest" to Pair("Pinterest", AppCategoryType.SOCIAL_MEDIA),

        // Communication
        "com.whatsapp" to Pair("WhatsApp", AppCategoryType.COMMUNICATION),
        "org.telegram.messenger" to Pair("Telegram", AppCategoryType.COMMUNICATION),
        "com.viber.voip" to Pair("Viber", AppCategoryType.COMMUNICATION),
        "com.skype.raider" to Pair("Skype", AppCategoryType.COMMUNICATION),
        "us.zoom.videomeetings" to Pair("Zoom", AppCategoryType.COMMUNICATION),
        "com.discord" to Pair("Discord", AppCategoryType.COMMUNICATION),
        "com.google.android.talk" to Pair("Google Chat", AppCategoryType.COMMUNICATION),

        // Entertainment
        "com.netflix.mediaclient" to Pair("Netflix", AppCategoryType.ENTERTAINMENT),
        "com.google.android.youtube" to Pair("YouTube", AppCategoryType.ENTERTAINMENT),
        "com.spotify.music" to Pair("Spotify", AppCategoryType.MUSIC),
        "com.amazon.avod.thirdpartyclient" to Pair("Prime Video", AppCategoryType.ENTERTAINMENT),
        "com.disney.disneyplus" to Pair("Disney+", AppCategoryType.ENTERTAINMENT),
        "tv.twitch.android.app" to Pair("Twitch", AppCategoryType.ENTERTAINMENT),

        // Productivity
        "com.microsoft.office.outlook" to Pair("Outlook", AppCategoryType.PRODUCTIVITY),
        "com.google.android.apps.docs.editors.docs" to Pair("Google Docs", AppCategoryType.PRODUCTIVITY),
        "com.microsoft.office.word" to Pair("Microsoft Word", AppCategoryType.PRODUCTIVITY),
        "com.microsoft.office.excel" to Pair("Excel", AppCategoryType.PRODUCTIVITY),
        "com.notion.id" to Pair("Notion", AppCategoryType.PRODUCTIVITY),
        "com.todoist" to Pair("Todoist", AppCategoryType.PRODUCTIVITY),
        "com.evernote" to Pair("Evernote", AppCategoryType.PRODUCTIVITY),
        "com.trello" to Pair("Trello", AppCategoryType.PRODUCTIVITY),
        "com.slack" to Pair("Slack", AppCategoryType.BUSINESS),

        // Education
        "com.duolingo" to Pair("Duolingo", AppCategoryType.EDUCATION),
        "org.khanacademy.android" to Pair("Khan Academy", AppCategoryType.EDUCATION),
        "com.coursera.android" to Pair("Coursera", AppCategoryType.EDUCATION),
        "com.udemy.android" to Pair("Udemy", AppCategoryType.EDUCATION),

        // Finance
        "com.paypal.android.p2pmobile" to Pair("PayPal", AppCategoryType.FINANCE),
        "com.square.cash" to Pair("Cash App", AppCategoryType.FINANCE),
        "com.coinbase.android" to Pair("Coinbase", AppCategoryType.FINANCE),
        "com.robinhood.android" to Pair("Robinhood", AppCategoryType.FINANCE),

        // Shopping
        "com.amazon.mShop.android.shopping" to Pair("Amazon", AppCategoryType.SHOPPING),
        "com.ebay.mobile" to Pair("eBay", AppCategoryType.SHOPPING),
        "com.alibaba.aliexpresshd" to Pair("AliExpress", AppCategoryType.SHOPPING),
        "com.etsy.android" to Pair("Etsy", AppCategoryType.SHOPPING),

        // Photography
        "com.adobe.lrmobile" to Pair("Lightroom", AppCategoryType.PHOTOGRAPHY),
        "com.vsco.cam" to Pair("VSCO", AppCategoryType.PHOTOGRAPHY),
        "com.canva.editor" to Pair("Canva", AppCategoryType.PHOTOGRAPHY),
        "com.adobe.photoshopmix" to Pair("Photoshop", AppCategoryType.PHOTOGRAPHY),

        // Games
        "com.king.candycrushsaga" to Pair("Candy Crush", AppCategoryType.GAMES),
        "com.supercell.clashofclans" to Pair("Clash of Clans", AppCategoryType.GAMES),
        "com.roblox.client" to Pair("Roblox", AppCategoryType.GAMES),
        "com.mojang.minecraftpe" to Pair("Minecraft", AppCategoryType.GAMES),

        // Health & Fitness
        "com.myfitnesspal.android" to Pair("MyFitnessPal", AppCategoryType.HEALTH_FITNESS),
        "com.strava" to Pair("Strava", AppCategoryType.HEALTH_FITNESS),
        "com.fitbit.FitbitMobile" to Pair("Fitbit", AppCategoryType.HEALTH_FITNESS),
        "com.nike.ntc" to Pair("Nike Training", AppCategoryType.HEALTH_FITNESS),

        // News
        "com.google.android.apps.magazines" to Pair("Google News", AppCategoryType.NEWS),
        "flipboard.app" to Pair("Flipboard", AppCategoryType.NEWS),
        "com.cnn.mobile.android.phone" to Pair("CNN", AppCategoryType.NEWS),
        "com.bbc.news" to Pair("BBC News", AppCategoryType.NEWS),

        // Utilities
        "com.google.android.apps.translate" to Pair("Google Translate", AppCategoryType.UTILITIES),
        "com.google.android.calculator" to Pair("Calculator", AppCategoryType.UTILITIES),
        "com.google.android.apps.maps" to Pair("Google Maps", AppCategoryType.UTILITIES),
        "com.android.chrome" to Pair("Chrome", AppCategoryType.UTILITIES),
        "com.google.android.gm" to Pair("Gmail", AppCategoryType.COMMUNICATION)
    )

    val productiveCategories = setOf(
        AppCategoryType.PRODUCTIVITY,
        AppCategoryType.EDUCATION,
        AppCategoryType.BUSINESS,
        AppCategoryType.HEALTH_FITNESS,
        AppCategoryType.FINANCE
    )

    fun getAppInfo(packageName: String): Pair<String, AppCategoryType> {
        return categoryMap[packageName] ?: Pair(
            packageName.split(".").lastOrNull()?.replaceFirstChar {
                if (it.isLowerCase()) it.titlecase() else it.toString()
            } ?: packageName,
            AppCategoryType.UNCATEGORIZED
        )
    }

    fun isProductiveApp(category: AppCategoryType): Boolean {
        return category in productiveCategories
    }

    fun getCategoryDisplayName(category: AppCategoryType): String {
        return when (category) {
            AppCategoryType.PRODUCTIVITY -> "Productivity"
            AppCategoryType.SOCIAL_MEDIA -> "Social Media"
            AppCategoryType.ENTERTAINMENT -> "Entertainment"
            AppCategoryType.COMMUNICATION -> "Communication"
            AppCategoryType.EDUCATION -> "Education"
            AppCategoryType.HEALTH_FITNESS -> "Health & Fitness"
            AppCategoryType.SHOPPING -> "Shopping"
            AppCategoryType.FINANCE -> "Finance"
            AppCategoryType.NEWS -> "News"
            AppCategoryType.GAMES -> "Games"
            AppCategoryType.UTILITIES -> "Utilities"
            AppCategoryType.PHOTOGRAPHY -> "Photography"
            AppCategoryType.MUSIC -> "Music"
            AppCategoryType.TRAVEL -> "Travel"
            AppCategoryType.FOOD_DRINK -> "Food & Drink"
            AppCategoryType.BUSINESS -> "Business"
            AppCategoryType.LIFESTYLE -> "Lifestyle"
            AppCategoryType.SPORTS -> "Sports"
            AppCategoryType.UNCATEGORIZED -> "Other"
        }
    }
}