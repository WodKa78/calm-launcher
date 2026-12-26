package app.calmtv.launcher.ui

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.billingclient.api.*
import app.calmtv.launcher.LauncherViewModel

/** One-time products. No consumables or recurring contracts. */
@Composable internal fun Store(vm:LauncherViewModel) {
    val activity=LocalContext.current as? Activity ?: return
    val ids=listOf("calm_premium","calm_supporter")
    var status by remember { mutableStateOf("Checking Google Play…") }
    var products by remember { mutableStateOf(emptyList<ProductDetails>()) }
    var refresh by remember { mutableIntStateOf(0) }
    val client=remember {
        BillingClient.newBuilder(activity).enableAutoServiceReconnection()
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .setListener { result,_ ->
                if(result.responseCode==BillingClient.BillingResponseCode.OK) refresh++
                else status="Purchase cancelled or unavailable"
            }.build()
    }
    DisposableEffect(client) {
        client.startConnection(object: BillingClientStateListener {
            override fun onBillingSetupFinished(result:BillingResult) {
                if(result.responseCode==BillingClient.BillingResponseCode.OK) refresh++
                else status="Google Play unavailable"
            }
            override fun onBillingServiceDisconnected() { status="Disconnected · restore to retry" }
        })
        onDispose { client.endConnection() }
    }
    LaunchedEffect(refresh) {
        if(refresh==0) return@LaunchedEffect
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { result,orders ->
            if(result.responseCode==BillingClient.BillingResponseCode.OK) {
                val owned=orders.filter { order -> order.purchaseState==Purchase.PurchaseState.PURCHASED &&
                    order.products.any { it in ids } && order.packageName==activity.packageName }
                vm.access.storePurchase(owned.isNotEmpty())
                vm.updateAccess()
                status=if(owned.isEmpty()) "One-time upgrade" else "Premium active"
                owned.filterNot { it.isAcknowledged }.forEach { order ->
                    client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(order.purchaseToken).build()) {
                        if(it.responseCode!=BillingClient.BillingResponseCode.OK) status="Please restore to retry acknowledgement"
                    }
                }
            } else status="Unable to check purchases"
        }
        val query=QueryProductDetailsParams.newBuilder().setProductList(ids.map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build()
        }).build()
        client.queryProductDetailsAsync(query) { result,details ->
            if(result.responseCode==BillingClient.BillingResponseCode.OK) products=details.productDetailsList
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Txt(status,size=13.sp)
        if(!vm.access.active) products.forEach { product ->
            product.oneTimePurchaseOfferDetails?.let { price ->
                PillButton(product.name+" · "+price.formattedPrice,{
                    val item=BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).build()
                    client.launchBillingFlow(activity,BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item)).build())
                })
            }
        }
        PillButton("Restore purchases",{ refresh++ })
    }
}
