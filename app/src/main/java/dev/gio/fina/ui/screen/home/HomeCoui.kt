package dev.gio.fina.ui.screen.home

import dev.gio.fina.ui.theme.LookConfig
import dev.gio.fina.ui.theme.HomeLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.gio.fina.ui.component.coui.ManagerPageScaffold
import dev.gio.fina.ui.component.coui.ManagerTopBarButton
import dev.gio.androidfakerxposed.R

/** [actions] are the rows under the cards. */
@Composable
fun HomePagerCoui(state: HomeState, onCheck: () -> Unit, bottomInnerPadding: Dp, actions: @Composable () -> Unit) {
    ManagerPageScaffold(
        title = stringResource(R.string.app_name),
        actions = {
            ManagerTopBarButton(onClick = onCheck, enabled = state.status != HomeStatus.Checking) {
                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.home_check))
            }
        },
    ) { modifier ->
        Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(TileSpacing)) {
            when (LookConfig.homeLayout) {
                HomeLayout.GRID -> GridHomeContent(state, onCheck)
                HomeLayout.DASHBOARD -> DashboardHomeContent(state, onCheck)
                HomeLayout.LIST -> {
                    StatusCard(state, onCheck)
                    InfoCard(state.facts)
                }
            }
            actions()
            Spacer(Modifier.height(bottomInnerPadding))
        }
    }
}
