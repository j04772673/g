package com.example.printshop

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

// ─── Data models ─────────────────────────────────────────────────────────────

data class Product(
    val id: Long,
    val name: String,
    val price: String,
    val description: String,
    val image: String,
    val model: String = "",
    val category: String = "Other",
    val colors: String = "",
    val stock: Int = 1,
    val outOfStock: Boolean = false
)

data class Order(
    val id: Long,
    val productName: String,
    val unitPrice: String,
    val quantity: Int,
    val color: String,
    val customer: String,
    val note: String,
    val date: String,
    val status: String = "New",
    val total: String
)

val CATEGORIES = listOf("All", "Fidget Toys", "Decorations", "Desk Accessories", "Other")
val ORDER_STATUSES = listOf("New", "Pending", "Completed", "Cancelled")

// ─── Colors ──────────────────────────────────────────────────────────────────

private val Ink = Color(0xFF0F172A)
private val Muted = Color(0xFF64748B)
private val Accent = Color(0xFF6366F1)
private val AccentDark = Color(0xFF4F46E5)
private val Canvas = Color(0xFFF8FAFC)
private val CardWhite = Color(0xFFFFFFFF)
private val SoftGreen = Color(0xFF10B981)
private val SoftAmber = Color(0xFFF59E0B)
private val SoftRed = Color(0xFFEF4444)
private val SoftBlue = Color(0xFF3B82F6)
private val BannerGradient = listOf(Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFFA855F7))

// ─── Activity ────────────────────────────────────────────────────────────────

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app always uses a light design, so keep the status bar icons dark.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(0, 0),
            navigationBarStyle = SystemBarStyle.light(0, 0)
        )
        if (savedInstanceState == null) {
            runCatching {
                val saved = getSharedPreferences("printshop_data", 0).getString("products", "") ?: ""
                deleteUnusedFiles(this, saved)
            }
        }
        setContent { PrintShopApp() }
    }
}

// ─── Root composable ─────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrintShopApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("printshop_data", 0) }

    fun loadProducts(): List<Product> = runCatching {
        val a = JSONArray(prefs.getString("products", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Product(
                id = o.getLong("id"),
                name = o.getString("name"),
                price = o.getString("price"),
                description = o.optString("description"),
                image = o.optString("image"),
                model = o.optString("model"),
                category = o.optString("category", "Other"),
                colors = o.optString("colors", ""),
                stock = o.optInt("stock", 1),
                outOfStock = o.optBoolean("outOfStock", false)
            )
        }
    }.getOrDefault(emptyList())

    fun loadOrders(): List<Order> = runCatching {
        val a = JSONArray(prefs.getString("orders", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Order(
                id = o.getLong("id"),
                productName = o.getString("productName"),
                unitPrice = o.optString("unitPrice", o.optString("price", "")),
                quantity = o.optInt("quantity", 1),
                color = o.optString("color", ""),
                customer = o.optString("customer"),
                note = o.optString("note"),
                date = o.optString("date"),
                status = o.optString("status", "New").let { s ->
                    when (s) {
                        "Waiting" -> "New"
                        "Printing" -> "Pending"
                        "Done" -> "Completed"
                        else -> s
                    }
                },
                total = o.optString("total", o.optString("price", ""))
            )
        }
    }.getOrDefault(emptyList())

    var products by remember { mutableStateOf(loadProducts()) }
    var orders by remember { mutableStateOf(loadOrders()) }
    var email by remember { mutableStateOf(prefs.getString("email", "") ?: "") }
    var shopName by remember { mutableStateOf(prefs.getString("shopName", "PrintShop") ?: "PrintShop") }
    var screen by rememberSaveable { mutableStateOf("shop") }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editing = products.find { it.id == editingId }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var orderProductId by rememberSaveable { mutableStateOf<Long?>(null) }
    val orderProduct = products.find { it.id == orderProductId }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingSnackbar by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingSnackbar) {
        pendingSnackbar?.let {
            snackbarHostState.showSnackbar(it)
            pendingSnackbar = null
        }
    }

    // The phone's Back button returns to the store before leaving the app.
    BackHandler(enabled = screen != "shop") { screen = "shop" }

    fun saveProducts(list: List<Product>) {
        products = list
        val a = JSONArray()
        list.forEach { p ->
            a.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("price", p.price)
                    .put("description", p.description)
                    .put("image", p.image)
                    .put("model", p.model)
                    .put("category", p.category)
                    .put("colors", p.colors)
                    .put("stock", p.stock)
                    .put("outOfStock", p.outOfStock)
            )
        }
        prefs.edit().putString("products", a.toString()).apply()
    }

    fun saveOrders(list: List<Order>) {
        orders = list
        val a = JSONArray()
        list.forEach { o ->
            a.put(
                JSONObject()
                    .put("id", o.id)
                    .put("productName", o.productName)
                    .put("unitPrice", o.unitPrice)
                    .put("quantity", o.quantity)
                    .put("color", o.color)
                    .put("customer", o.customer)
                    .put("note", o.note)
                    .put("date", o.date)
                    .put("status", o.status)
                    .put("total", o.total)
            )
        }
        prefs.edit().putString("orders", a.toString()).apply()
    }

    /** Reliable email intent that fills Gmail subject + body correctly. */
    fun openOrderEmail(order: Order, modelUri: String) {
        val body = buildString {
            appendLine("New PrintShop Order Request")
            appendLine("────────────────────────────")
            appendLine()
            appendLine("Product: ${order.productName}")
            appendLine("Unit price: ${order.unitPrice}")
            appendLine("Quantity: ${order.quantity}")
            appendLine("Total: ${order.total}")
            if (order.color.isNotBlank()) appendLine("Color requested: ${order.color}")
            appendLine("Customer name: ${order.customer.ifBlank { "(not provided)" }}")
            if (order.note.isNotBlank()) appendLine("Special instructions: ${order.note}")
            appendLine()
            appendLine("Date & time: ${order.date}")
            appendLine()
            appendLine("— Sent from PrintShop on Android")
        }

        fun emailIntent(attachment: Uri?) = Intent(Intent.ACTION_SEND).apply {
            // The selector limits the choice to email apps.
            selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            type = if (attachment != null) "application/octet-stream" else "text/plain"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(email.trim()))
            putExtra(Intent.EXTRA_SUBJECT, "New order: ${order.productName} × ${order.quantity}")
            putExtra(Intent.EXTRA_TEXT, body)
            if (attachment != null) {
                putExtra(Intent.EXTRA_STREAM, attachment)
                clipData = android.content.ClipData.newRawUri("model", attachment)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val attachment = if (modelUri.isBlank()) null
            else runCatching { shareableUri(context, modelUri) }.getOrNull()
        runCatching { context.startActivity(emailIntent(attachment)) }
            // If the 3D file can't be shared, the order itself should still be emailed.
            .recoverCatching { context.startActivity(emailIntent(null)) }
            .onFailure {
                Toast.makeText(
                    context,
                    "Order was saved, but no email app could be opened.",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Accent,
            onPrimary = Color.White,
            secondary = AccentDark,
            background = Canvas,
            surface = CardWhite,
            onSurface = Ink,
            surfaceVariant = Color(0xFFF1F5F9)
        )
    ) {
        Scaffold(
            containerColor = Canvas,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Surface(
                    color = CardWhite,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                shopName,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = Ink,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                when (screen) {
                                    "shop" -> "Your local storefront"
                                    "orders" -> "Order management"
                                    else -> "Settings"
                                },
                                fontSize = 11.sp,
                                color = Muted,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        IconButton(onClick = { settingsOpen = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Ink)
                        }
                    }
                }
            },
            floatingActionButton = {
                if (screen == "shop") {
                    FloatingActionButton(
                        onClick = { editingId = null; showAdd = true },
                        containerColor = Accent,
                        contentColor = Color.White,
                        shape = CircleShape,
                        elevation = FloatingActionButtonDefaults.elevation(6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add product")
                    }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = CardWhite,
                    tonalElevation = 8.dp
                ) {
                    NavigationBarItem(
                        selected = screen == "shop",
                        onClick = { screen = "shop" },
                        icon = {
                            Icon(
                                if (screen == "shop") Icons.Filled.Storefront else Icons.Outlined.Storefront,
                                contentDescription = null
                            )
                        },
                        label = { Text("Store") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Accent,
                            selectedTextColor = Accent,
                            indicatorColor = Accent.copy(alpha = 0.12f)
                        )
                    )
                    NavigationBarItem(
                        selected = screen == "orders",
                        onClick = { screen = "orders" },
                        icon = {
                            BadgedBox(badge = {
                                val newCount = orders.count { it.status == "New" }
                                if (newCount > 0) Badge { Text(newCount.toString()) }
                            }) {
                                Icon(
                                    if (screen == "orders") Icons.AutoMirrored.Filled.ReceiptLong else Icons.AutoMirrored.Outlined.ReceiptLong,
                                    contentDescription = null
                                )
                            }
                        },
                        label = { Text("Orders") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Accent,
                            selectedTextColor = Accent,
                            indicatorColor = Accent.copy(alpha = 0.12f)
                        )
                    )
                }
            }
        ) { padding ->
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(160))
                },
                label = "screen"
            ) { target ->
                when (target) {
                    "shop" -> StoreScreen(
                        modifier = Modifier.padding(padding),
                        products = products,
                        shopName = shopName,
                        onOrder = { orderProductId = it.id },
                        onEdit = { editingId = it.id; showAdd = true },
                        onDelete = { p -> saveProducts(products.filterNot { it.id == p.id }) },
                        onToggleStock = { p ->
                            saveProducts(products.map {
                                if (it.id == p.id) {
                                    val restock = it.outOfStock || it.stock == 0
                                    it.copy(
                                        outOfStock = !restock,
                                        stock = if (restock) maxOf(1, it.stock) else it.stock
                                    )
                                } else it
                            })
                        }
                    )
                    else -> OrdersScreen(
                        modifier = Modifier.padding(padding),
                        orders = orders,
                        onDelete = { o -> saveOrders(orders.filterNot { it.id == o.id }) },
                        onStatusChange = { o, status ->
                            saveOrders(orders.map {
                                if (it.id == o.id) it.copy(status = status) else it
                            })
                        }
                    )
                }
            }
        }

        if (showAdd) {
            ProductDialog(
                initial = editing,
                onDismiss = { showAdd = false },
                onSave = { p ->
                    val isNew = editing == null
                    val updated = if (isNew) products + p else products.map { if (it.id == p.id) p else it }
                    saveProducts(updated)
                    showAdd = false
                    pendingSnackbar = if (isNew) "Product added" else "Product updated"
                }
            )
        }

        orderProduct?.let { p ->
            OrderDialog(
                product = p,
                emailsShop = email.isNotBlank(),
                onDismiss = { orderProductId = null },
                onSubmit = { customer, note, qty, color, totalStr ->
                    val dateStr = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault()).format(Date())
                    val order = Order(
                        id = System.currentTimeMillis(),
                        productName = p.name,
                        unitPrice = p.price,
                        quantity = qty,
                        color = color,
                        customer = customer,
                        note = note,
                        date = dateStr,
                        status = "New",
                        total = totalStr
                    )
                    // Always save locally first
                    saveOrders(listOf(order) + orders)
                    orderProductId = null
                    pendingSnackbar = "Order saved locally"

                    // Optionally open email — user must press Send
                    if (email.isNotBlank()) {
                        openOrderEmail(order, p.model)
                    }
                }
            )
        }

        if (settingsOpen) {
            SettingsDialog(
                shopName = shopName,
                email = email,
                onDismiss = { settingsOpen = false },
                onSave = { name, mail ->
                    shopName = name.ifBlank { "PrintShop" }
                    email = mail.trim()
                    prefs.edit().putString("shopName", shopName).putString("email", email).apply()
                    settingsOpen = false
                    pendingSnackbar = "Settings saved"
                }
            )
        }
    }
}

// ─── Store screen ────────────────────────────────────────────────────────────

@Composable
private fun StoreScreen(
    modifier: Modifier,
    products: List<Product>,
    shopName: String,
    onOrder: (Product) -> Unit,
    onEdit: (Product) -> Unit,
    onDelete: (Product) -> Unit,
    onToggleStock: (Product) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var sortByPrice by remember { mutableStateOf(false) } // false = default, true = low→high then toggle

    val filtered = remember(products, search, selectedCategory, sortByPrice) {
        var list = products
        if (selectedCategory != "All") {
            list = list.filter { it.category.equals(selectedCategory, ignoreCase = true) }
        }
        if (search.isNotBlank()) {
            val q = search.trim().lowercase()
            list = list.filter {
                it.name.lowercase().contains(q) ||
                    it.description.lowercase().contains(q) ||
                    it.category.lowercase().contains(q)
            }
        }
        if (sortByPrice) {
            list = list.sortedBy { parsePrice(it.price)?.value ?: Double.MAX_VALUE.toBigDecimal() }
        }
        list
    }

    Column(modifier.fillMaxSize()) {
        // Banner
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.horizontalGradient(BannerGradient))
                .padding(20.dp)
        ) {
            Column {
                Text(
                    shopName.uppercase(),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Handmade prints,\nmade for you.",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 28.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            "${products.size} product${if (products.size != 1) "s" else ""}",
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            "Local only",
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Search + sort
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Search products…", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
                trailingIcon = {
                    if (search.isNotBlank()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Default.Close, null, tint = Muted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Accent,
                    unfocusedBorderColor = Color(0xFFE2E8F0),
                    focusedContainerColor = CardWhite,
                    unfocusedContainerColor = CardWhite
                )
            )
            FilledTonalIconButton(
                onClick = { sortByPrice = !sortByPrice },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (sortByPrice) Accent.copy(alpha = 0.15f) else Color(0xFFF1F5F9)
                )
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Sort,
                    contentDescription = "Sort by price",
                    tint = if (sortByPrice) Accent else Muted
                )
            }
        }

        // Categories
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(CATEGORIES) { cat ->
                val selected = selectedCategory == cat
                FilterChip(
                    selected = selected,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat, fontSize = 13.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Accent,
                        selectedLabelColor = Color.White
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
            }
        }

        if (filtered.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Accent.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Inventory2, null, tint = Accent, modifier = Modifier.size(36.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    if (products.isEmpty()) "Your storefront is empty"
                    else "No products match",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
                Text(
                    if (products.isEmpty()) "Tap + to add your first product"
                    else "Try a different search or category",
                    color = Muted,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { p ->
                    ProductCard(
                        product = p,
                        onOrder = { onOrder(p) },
                        onEdit = { onEdit(p) },
                        onDelete = { onDelete(p) },
                        onToggleStock = { onToggleStock(p) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductCard(
    product: Product,
    onOrder: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleStock: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    var show3d by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val unavailable = product.outOfStock || product.stock == 0

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = "Delete ${product.name}?",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete() }
        )
    }

    if (show3d && product.model.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { show3d = false },
            title = { Text(product.name, fontWeight = FontWeight.Bold) },
            text = { StlViewer(product.model, Modifier.fillMaxWidth().height(320.dp)) },
            confirmButton = {
                TextButton(onClick = { show3d = false }) { Text("Close") }
            }
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(18.dp), ambientColor = Color.Black.copy(alpha = 0.06f))
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(Color(0xFFF1F5F9))
            ) {
                if (product.image.isNotBlank()) {
                    AsyncImage(
                        model = product.image,
                        contentDescription = product.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Inventory2,
                            null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                // Out of stock overlay
                if (unavailable) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = SoftRed,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                "OUT OF STOCK",
                                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Category chip
                Surface(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    color = Color.White.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        product.category,
                        Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                }

                // Menu
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                    IconButton(
                        onClick = { menu = true },
                        modifier = Modifier
                            .size(32.dp)
                            .background(Color.White.copy(alpha = 0.92f), CircleShape)
                    ) {
                        Icon(Icons.Default.MoreVert, "Product options", tint = Ink, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            onClick = { menu = false; onEdit() },
                            leadingIcon = { Icon(Icons.Default.Edit, null) }
                        )
                        DropdownMenuItem(
                            text = { Text(if (unavailable) "Mark in stock" else "Mark out of stock") },
                            onClick = { menu = false; onToggleStock() },
                            leadingIcon = {
                                Icon(
                                    if (unavailable) Icons.Default.CheckCircle else Icons.Default.RemoveShoppingCart,
                                    null
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = SoftRed) },
                            onClick = { menu = false; confirmDelete = true },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = SoftRed) }
                        )
                    }
                }
            }

            Column(Modifier.padding(12.dp)) {
                Text(
                    product.name,
                    color = Ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (product.description.isNotBlank()) {
                    Text(
                        product.description,
                        color = Muted,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        product.price,
                        color = Accent,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black
                    )
                    if (!unavailable) {
                        Text(
                            "${product.stock} left",
                            color = Muted,
                            fontSize = 11.sp
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (product.model.isNotBlank()) {
                    OutlinedButton(
                        onClick = { show3d = true },
                        modifier = Modifier.fillMaxWidth().height(36.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(Icons.Default.ViewInAr, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("3D View", fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Button(
                    onClick = onOrder,
                    enabled = !unavailable,
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        disabledContainerColor = Color(0xFFE2E8F0)
                    )
                ) {
                    Icon(Icons.Default.ShoppingBag, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (unavailable) "Unavailable" else "Request Order",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

// ─── Orders screen ───────────────────────────────────────────────────────────

@Composable
private fun OrdersScreen(
    modifier: Modifier,
    orders: List<Order>,
    onDelete: (Order) -> Unit,
    onStatusChange: (Order, String) -> Unit
) {
    var filter by remember { mutableStateOf("All") }
    val filters = listOf("All") + ORDER_STATUSES

    val filtered = remember(orders, filter) {
        if (filter == "All") orders else orders.filter { it.status == filter }
    }

    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Orders", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
            Text(
                "${orders.size} total · saved on this phone",
                color = Muted,
                fontSize = 13.sp
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filters) { f ->
                val count = if (f == "All") orders.size else orders.count { it.status == f }
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text("$f ($count)", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = when (f) {
                            "New" -> SoftBlue
                            "Pending" -> SoftAmber
                            "Completed" -> SoftGreen
                            "Cancelled" -> SoftRed
                            else -> Accent
                        },
                        selectedLabelColor = Color.White
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Inbox,
                        null,
                        tint = Color(0xFFCBD5E1),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No orders here", color = Muted, fontSize = 15.sp)
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.id }) { order ->
                    OrderCard(
                        order = order,
                        onDelete = { onDelete(order) },
                        onStatusChange = { s -> onStatusChange(order, s) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderCard(
    order: Order,
    onDelete: () -> Unit,
    onStatusChange: (String) -> Unit
) {
    var statusMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = "Delete this order?",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete() }
        )
    }

    val statusColor = when (order.status) {
        "New" -> SoftBlue
        "Pending" -> SoftAmber
        "Completed" -> SoftGreen
        "Cancelled" -> SoftRed
        else -> Muted
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        order.productName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(order.date, color = Muted, fontSize = 12.sp)
                }
                Surface(
                    color = statusColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        order.status,
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = Color(0xFFF1F5F9))
            Spacer(Modifier.height(10.dp))

            DetailRow("Customer", order.customer.ifBlank { "—" })
            DetailRow("Quantity", order.quantity.toString())
            if (order.color.isNotBlank()) DetailRow("Color", order.color)
            DetailRow("Unit price", order.unitPrice)
            DetailRow("Total", order.total, highlight = true)
            if (order.note.isNotBlank()) DetailRow("Notes", order.note)

            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box {
                    OutlinedButton(
                        onClick = { statusMenu = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text("Status", fontSize = 12.sp)
                        Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                        ORDER_STATUSES.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s) },
                                onClick = { statusMenu = false; onStatusChange(s) },
                                leadingIcon = {
                                    if (s == order.status) Icon(Icons.Default.Check, null, tint = Accent)
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = SoftRed)
                }
            }
        }
    }
}

@Composable
private fun ConfirmDeleteDialog(title: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text("This can’t be undone.") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Delete", color = SoftRed) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String, highlight: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(
            value,
            color = if (highlight) Accent else Ink,
            fontSize = 13.sp,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false).padding(start = 12.dp)
        )
    }
}

// ─── Product dialog (add / edit) ─────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductDialog(
    initial: Product?,
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit
) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var price by rememberSaveable { mutableStateOf(initial?.price ?: "") }
    var description by rememberSaveable { mutableStateOf(initial?.description ?: "") }
    var image by rememberSaveable { mutableStateOf(initial?.image ?: "") }
    var model by rememberSaveable { mutableStateOf(initial?.model ?: "") }
    var category by rememberSaveable { mutableStateOf(initial?.category ?: "Other") }
    var colors by rememberSaveable { mutableStateOf(initial?.colors ?: "") }
    var stock by rememberSaveable { mutableStateOf(initial?.stock?.toString() ?: "1") }
    var outOfStock by rememberSaveable { mutableStateOf(initial?.outOfStock ?: false) }
    var categoryExpanded by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }

    // Copies a picked file into the app, then hands its saved address to onSaved.
    fun import(uri: Uri, dir: String, extension: String, onSaved: (String) -> Unit) {
        importing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { importFile(context, uri, dir, extension) }
            }
            importing = false
            result.onSuccess(onSaved).onFailure {
                Toast.makeText(context, "Couldn’t read that file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Saved so the photo still arrives if Android restarts the app behind the camera.
    val cameraPath = rememberSaveable {
        File(context.cacheDir, "camera/photo_${System.currentTimeMillis()}.jpg").path
    }
    val cameraUri = remember(cameraPath) {
        val file = File(cameraPath).also { it.parentFile?.mkdirs() }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) import(uri, IMAGE_DIR, "jpg") { image = it }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) import(cameraUri, IMAGE_DIR, "jpg") { image = it }
    }

    fun openCamera() {
        runCatching { cameraLauncher.launch(cameraUri) }.onFailure {
            Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) openCamera()
        else Toast.makeText(context, "Camera permission needed", Toast.LENGTH_SHORT).show()
    }

    val modelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) import(uri, MODEL_DIR, "stl") { model = it }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(0.95f),
        title = {
            Text(
                if (initial == null) "Add product" else "Edit product",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Image preview + pickers
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFF1F5F9))
                        .clickable { galleryLauncher.launch("image/*") },
                    contentAlignment = Alignment.Center
                ) {
                    if (image.isNotBlank()) {
                        AsyncImage(
                            model = image,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.AddAPhoto, null, tint = Muted, modifier = Modifier.size(32.dp))
                            Text("Add photo", color = Muted, fontSize = 12.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { galleryLauncher.launch("image/*") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Gallery", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            val hasPerm = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasPerm) openCamera()
                            else permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Camera", fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = { Text("Price (e.g. $12.00)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                // Category dropdown
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = it }
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(categoryExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        CATEGORIES.filter { it != "All" }.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat) },
                                onClick = {
                                    category = cat
                                    categoryExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = colors,
                    onValueChange = { colors = it },
                    label = { Text("Available colors (comma-separated)") },
                    placeholder = { Text("Red, Blue, Black") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = stock,
                    onValueChange = { stock = it.filter { c -> c.isDigit() } },
                    label = { Text("Stock quantity") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Out of stock", modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Switch(checked = outOfStock, onCheckedChange = { outOfStock = it })
                }

                // STL model
                OutlinedButton(
                    onClick = { modelLauncher.launch("*/*") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.ViewInAr, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (model.isNotBlank()) "STL attached ✓" else "Attach STL model (optional)",
                        fontSize = 13.sp
                    )
                }
                if (model.isNotBlank()) {
                    TextButton(onClick = { model = "" }) {
                        Text("Remove STL", color = SoftRed, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && price.isNotBlank() && !importing,
                onClick = {
                    onSave(
                        Product(
                            id = initial?.id ?: System.currentTimeMillis(),
                            name = name.trim(),
                            price = price.trim(),
                            description = description.trim(),
                            image = image,
                            model = model,
                            category = category,
                            colors = colors.trim(),
                            stock = stock.toIntOrNull() ?: 1,
                            outOfStock = outOfStock
                        )
                    )
                },
                shape = RoundedCornerShape(10.dp)
            ) { Text(if (initial == null) "Add product" else "Save changes") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ─── Order dialog ────────────────────────────────────────────────────────────

@Composable
private fun OrderDialog(
    product: Product,
    emailsShop: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (customer: String, note: String, qty: Int, color: String, total: String) -> Unit
) {
    var customer by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableIntStateOf(1) }
    val colorOptions = remember(product.colors) {
        product.colors.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }
    var selectedColor by rememberSaveable {
        mutableStateOf(colorOptions.firstOrNull() ?: "")
    }

    val totalStr = orderTotal(product.price, quantity)
    val maxQuantity = maxOf(1, product.stock)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Request order", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                // Product summary
                Surface(
                    color = Accent.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(product.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink)
                        Text(product.price + " each", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                OutlinedTextField(
                    value = customer,
                    onValueChange = { customer = it },
                    label = { Text("Your name (required)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Quantity stepper
                Text("Quantity", fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { if (quantity > 1) quantity-- },
                        enabled = quantity > 1
                    ) {
                        Icon(Icons.Default.Remove, "Decrease quantity")
                    }
                    Text(
                        quantity.toString(),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                        modifier = Modifier.widthIn(min = 32.dp),
                        textAlign = TextAlign.Center
                    )
                    FilledTonalIconButton(
                        onClick = { if (quantity < maxQuantity) quantity++ },
                        enabled = quantity < maxQuantity
                    ) {
                        Icon(Icons.Default.Add, "Increase quantity")
                    }
                }

                // Color selection
                if (colorOptions.isNotEmpty()) {
                    Text("Color", fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(colorOptions) { c ->
                            FilterChip(
                                selected = selectedColor == c,
                                onClick = { selectedColor = c },
                                label = { Text(c) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Accent,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = selectedColor,
                        onValueChange = { selectedColor = it },
                        label = { Text("Color requested (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Details / special instructions (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                // Total
                Surface(
                    color = Color(0xFFF1F5F9),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Total", fontWeight = FontWeight.SemiBold, color = Ink)
                        Text(
                            totalStr,
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Accent
                        )
                    }
                }

                Text(
                    if (!emailsShop) "Your order is saved on this phone."
                    else "Your order is saved on this phone first. Your email app will open with the order details filled in; press Send there to email the shop.",
                    color = Muted,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            Button(
                enabled = customer.isNotBlank(),
                onClick = {
                    onSubmit(
                        customer.trim(),
                        note.trim(),
                        quantity,
                        selectedColor.trim(),
                        totalStr
                    )
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
                modifier = Modifier.height(44.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Send Order", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ─── Settings dialog ─────────────────────────────────────────────────────────

@Composable
private fun SettingsDialog(
    shopName: String,
    email: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(shopName) }
    var mail by rememberSaveable { mutableStateOf(email) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Store settings", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Store name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mail,
                    onValueChange = { mail = it },
                    label = { Text("Order email address") },
                    placeholder = { Text("you@gmail.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Orders are always saved inside the app. When an email address is set, the Request Order button opens your email app with the order details filled in — you still need to press Send.",
                    color = Muted,
                    fontSize = 12.sp
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, mail) }, shape = RoundedCornerShape(10.dp)) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
