package yos.music.player.ui.navigation.cirro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.TransformOrigin
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDeepLink
import androidx.navigation.NavDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.Navigator
import androidx.navigation.get
import kotlinx.coroutines.flow.StateFlow

/**
 * 非卡片（非 [NavigationCaller]）路由的可选转场样式。
 */
@Immutable
sealed interface CirroRouteTransitionStyle {
    /** 默认平滑淡入淡出。 */
    data object PlainFade : CirroRouteTransitionStyle

    /**
     * 锚定入口方向的景深弹簧转场（例如主页右上角搜索入口 → 搜索页）：
     * - 进入时页面从 [transformOrigin] 方向轻度放大并柔和浮现，底页同步轻微景深后退；
     * - 返回时原路可打断地收回；
     * - 若用户关闭「连续转场」，自动退化为 [PlainFade]。
     */
    @Immutable
    data class OriginDepth(
        val transformOrigin: TransformOrigin = TransformOrigin(0.84f, 0.08f),
        val enterInitialScale: Float = 0.94f,
        val enterTranslationYDp: Float = -8f,
        val underlayMinScale: Float = 0.965f,
    ) : CirroRouteTransitionStyle
}

/**
 * 面向 [CirroNavHost] 的公开 Jetpack Navigation [Navigator]。
 *
 * 与默认 `ComposeNavigator` 共享完全一致的 `NavHostController`、`NavBackStackEntry`、
 * `ViewModelStore`、`Lifecycle`、`SavedStateRegistry` 语义，但公开暴露 `Destination.content`
 * 与转场完成回调，使 [CirroNavHost] 能够 1:1 执行 Cirro 的连续卡片缩放转场引擎。
 */
@Navigator.Name(CirroComposeNavigator.NAME)
class CirroComposeNavigator : Navigator<CirroComposeNavigator.Destination>() {

    val backStack: StateFlow<List<NavBackStackEntry>>
        get() = state.backStack

    val transitionsInProgress: StateFlow<Set<NavBackStackEntry>>
        get() = state.transitionsInProgress

    override fun createDestination(): Destination = Destination(this) {}

    override fun navigate(
        entries: List<NavBackStackEntry>,
        navOptions: NavOptions?,
        navigatorExtras: Extras?,
    ) {
        entries.forEach { entry ->
            state.pushWithTransition(entry)
        }
    }

    override fun popBackStack(popUpTo: NavBackStackEntry, savedState: Boolean) {
        if (!savedState) {
            val currentStack = state.backStack.value
            val popIndex = currentStack.lastIndexOf(popUpTo)
            if (popIndex >= 0 && popIndex < currentStack.lastIndex) {
                for (i in (popIndex + 1)..currentStack.lastIndex) {
                    state.prepareForTransition(currentStack[i])
                }
            }
        }
        state.popWithTransition(popUpTo, savedState)
    }

    fun onTransitionComplete(entry: NavBackStackEntry) {
        state.markTransitionComplete(entry)
    }

    class Destination(
        navigator: CirroComposeNavigator,
        val transitionStyle: CirroRouteTransitionStyle = CirroRouteTransitionStyle.PlainFade,
        val content: @Composable (NavBackStackEntry) -> Unit,
    ) : NavDestination(navigator)

    companion object {
        const val NAME = "cirro_composable"
    }
}

/**
 * 与 `androidx.navigation.compose.composable` 同名的图构建 DSL，
 * 将路由注册到 [CirroComposeNavigator]，保证 `HomeNavHost` / `LibraryNavHost` /
 * `FavoritesNavHost` / `SearchNavHost` / `ArtistGraph` / `SettingsGraph` 及
 * `HouseGraphParityTest` 零改动式无缝衔接。
 */
fun NavGraphBuilder.composable(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    deepLinks: List<NavDeepLink> = emptyList(),
    transitionStyle: CirroRouteTransitionStyle = CirroRouteTransitionStyle.PlainFade,
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    addDestination(
        CirroComposeNavigator.Destination(
            navigator = provider[CirroComposeNavigator::class],
            transitionStyle = transitionStyle,
            content = content,
        ).apply {
            this.route = route
            arguments.forEach { (argumentName, argument) ->
                addArgument(argumentName, argument)
            }
            deepLinks.forEach { deepLink ->
                addDeepLink(deepLink)
            }
        }
    )
}
