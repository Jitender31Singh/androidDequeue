package com.appvendor.main

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.appvendor.core.navigation.Routes
import com.appvendor.main.components.AppDrawer
import com.appvendor.main.components.AppTopBar
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
    mainNavController: NavController,
    modifier: Modifier = Modifier,
    viewModel: MainViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nestedNavController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    
    val navBackStackEntry by nestedNavController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Routes.Dashboard::class.qualifiedName ?: ""

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !com.appvendor.feature_auth.domain.model.AppRolePolicy.isKitchen(state.userRoles),
        drawerContent = {
            AppDrawer(
                shopName = state.shopName,
                userEmail = state.userEmail,
                logoUrl = state.logoUrl,
                currentRoute = currentRoute,
                userPermissions = state.userPermissions,
                userRoles = state.userRoles,
                tableConfigEnabled = state.tableConfigEnabled,
                onNavigateToRoute = { route ->
                    scope.launch { drawerState.close() }
                    nestedNavController.navigate(route) {
                        popUpTo(Routes.Dashboard::class.qualifiedName ?: "") {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onLogoutClick = {
                    scope.launch { drawerState.close() }
                    viewModel.logout()
                }
            )
        },
        modifier = modifier
    ) {
        Scaffold(
            topBar = {
                AppTopBar(
                    shopName = state.shopName,
                    isBusinessActive = state.isBusinessActive,
                    userRoles = state.userRoles,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onToggleActive = viewModel::toggleBusinessActive,
                    onLogoutClick = {
                        viewModel.logout()
                    }
                )
            },
            bottomBar = {
                com.appvendor.main.components.CardNavigationBar(
                    currentRoute = currentRoute,
                    userPermissions = state.userPermissions,
                    userRoles = state.userRoles,
                    tableConfigEnabled = state.tableConfigEnabled,
                    onNavigate = { route ->
                        nestedNavController.navigate(route) {
                            popUpTo(nestedNavController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        ) { paddingValues ->
            NavHost(
                navController = nestedNavController,
                startDestination = Routes.Dashboard::class.qualifiedName ?: "dashboard",
                modifier = Modifier.padding(paddingValues)
            ) {
                // TODO: Replace these stubs with actual screens when implementing them
                composable(Routes.Dashboard::class.qualifiedName ?: "dashboard") {
                    val dashboardViewModel: com.appvendor.feature_dashboard.presentation.DashboardViewModel = hiltViewModel()
                    com.appvendor.feature_dashboard.presentation.DashboardScreen(
                        viewModel = dashboardViewModel,
                        userName = state.userName,
                        onViewAllOrdersClick = {
                            nestedNavController.navigate(Routes.Orders::class.qualifiedName ?: "orders") {
                                popUpTo(nestedNavController.graph.startDestinationId) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
                composable(Routes.Orders::class.qualifiedName ?: "orders") {
                    val vm: com.appvendor.feature_orders.presentation.active.ActiveOrdersViewModel = hiltViewModel()
                    com.appvendor.feature_orders.presentation.active.ActiveOrdersScreen(
                        viewModel = vm,
                        onOrderClick = { orderId ->
                            nestedNavController.navigate("order_detail/$orderId")
                        }
                    )
                }
                composable(Routes.Tables::class.qualifiedName ?: "tables") {
                    val vm: com.appvendor.feature_tables.presentation.TablesViewModel = hiltViewModel()
                    com.appvendor.feature_tables.presentation.TablesScreen(
                        viewModel = vm,
                        onCreateOrderForTable = { tableId, tableNumber ->
                            nestedNavController.navigate("pos?tableId=$tableId&tableNumber=$tableNumber")
                        },
                        onOrderClick = { orderId ->
                            nestedNavController.navigate("order_detail/$orderId")
                        }
                    )
                }
                composable(
                    route = "pos?tableId={tableId}&tableNumber={tableNumber}",
                    arguments = listOf(
                        androidx.navigation.navArgument("tableId") {
                            type = androidx.navigation.NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        androidx.navigation.navArgument("tableNumber") {
                            type = androidx.navigation.NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) {
                    val vm: com.appvendor.feature_pos.presentation.PosViewModel = hiltViewModel()
                    com.appvendor.feature_pos.presentation.PosScreen(
                        viewModel = vm,
                        onOrderCreated = {
                            nestedNavController.navigate(Routes.Orders::class.qualifiedName ?: "orders") {
                                popUpTo(nestedNavController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                            }
                        }
                    )
                }
                composable(
                    route = "order_detail/{orderId}",
                    deepLinks = listOf(androidx.navigation.navDeepLink { uriPattern = "appvendor://order_detail/{orderId}" })
                ) {
                    val vm: com.appvendor.feature_orders.presentation.detail.OrderDetailViewModel = hiltViewModel()
                    com.appvendor.feature_orders.presentation.detail.OrderDetailScreen(
                        viewModel = vm,
                        onBack = { nestedNavController.popBackStack() }
                    )
                }
            }
        }
    }
}
