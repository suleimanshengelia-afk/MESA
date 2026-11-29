package com.shenselstudio.mesa.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.CallLogEntry
import com.shenselstudio.mesa.data.MesaStore
import com.shenselstudio.mesa.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    selectedTab: Int,
    onTabChange: (Int) -> Unit,
    onChatClick: (String, String) -> Unit,
    onCommunityClick: (Int) -> Unit,
    onCommunityOpenChat: (Int) -> Unit = onCommunityClick,
    onSettingsClick: () -> Unit,
    onCallClick: (CallLogEntry) -> Unit = {}
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var showNewChat by remember { mutableStateOf(false) }
    var showFavorites by remember { mutableStateOf(false) }
    var showCreateCommunity by remember { mutableStateOf(false) }
    var createKind by remember { mutableStateOf("group") }

    LaunchedEffect(selectedTab) { searchQuery = "" }

    BackHandler(enabled = showNewChat || showFavorites || showCreateCommunity) {
        when {
            showCreateCommunity -> showCreateCommunity = false
            showFavorites -> showFavorites = false
            showNewChat -> showNewChat = false
        }
    }

    if (showNewChat) {
        NewChatScreen(
            onBackClick = { showNewChat = false },
            onContactClick = { contact ->
                showNewChat = false
                onChatClick(contact.name, contact.phoneNumber)
            },
            onNewCommunityClick = {
                showNewChat = false
                createKind = "group"
                showCreateCommunity = true
            }
        )
        return
    }

    if (showFavorites) {
        FavoritesScreen(
            onBackClick = { showFavorites = false },
            onItemClick = { id, isCommunity ->
                showFavorites = false
                if (isCommunity) onCommunityClick(id.toIntOrNull() ?: 0)
                else onChatClick(id, id)
            }
        )
        return
    }

    if (showCreateCommunity) {
        CreateCommunityScreen(
            initialKind = createKind,
            onBackClick = { showCreateCommunity = false },
            onCreated = { id ->
                showCreateCommunity = false
                onTabChange(2)
                onCommunityClick(id)
            }
        )
        return
    }

    // Локализованные вкладки
    val navItems = listOf(
        stringResource(id = R.string.tab_chats),
        stringResource(id = R.string.tab_updates),
        stringResource(id = R.string.tab_communities),
        stringResource(id = R.string.tab_calls)
    )
    val navIcons = listOf(
        Icons.Outlined.Chat,
        Icons.Outlined.Update,
        Icons.Outlined.Groups,
        Icons.Outlined.Call
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "MESA",
                        color = MintGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp
                    )
                },
                actions = {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, "Menu", tint = MintGreen)
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(SurfaceGray)
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(id = R.string.menu_new_group), color = MintGreen) },
                            onClick = {
                                menuExpanded = false
                                createKind = "group"
                                showCreateCommunity = true
                            },
                            leadingIcon = { Icon(Icons.Default.Groups, null, tint = MintGreen) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(id = R.string.menu_new_channel), color = MintGreen) },
                            onClick = {
                                menuExpanded = false
                                createKind = "channel"
                                showCreateCommunity = true
                            },
                            leadingIcon = { Icon(Icons.Default.Campaign, null, tint = MintGreen) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(id = R.string.menu_favorites), color = MintGreen) },
                            onClick = { menuExpanded = false; showFavorites = true },
                            leadingIcon = { Icon(Icons.Default.Star, null, tint = MintGreen) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(id = R.string.menu_read_all), color = MintGreen) },
                            onClick = { menuExpanded = false; MesaStore.markAllRead() },
                            leadingIcon = { Icon(Icons.Default.DoneAll, null, tint = MintGreen) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(id = R.string.menu_settings), color = MintGreen) },
                            onClick = { menuExpanded = false; onSettingsClick() },
                            leadingIcon = { Icon(Icons.Default.Settings, null, tint = MintGreen) }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = PurpleBackground) {
                navItems.forEachIndexed { index, item ->
                    NavigationBarItem(
                        icon = { Icon(navIcons[index], item) },
                        label = { Text(item, fontSize = 12.sp) },
                        selected = selectedTab == index,
                        onClick = { onTabChange(index) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MintGreen,
                            selectedTextColor = MintGreen,
                            unselectedIconColor = MintGreen.copy(alpha = 0.5f),
                            unselectedTextColor = MintGreen.copy(alpha = 0.5f),
                            indicatorColor = MintGreen.copy(alpha = 0.2f)
                        )
                    )
                }
            }
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = { showNewChat = true },
                    containerColor = MintGreen,
                    contentColor = DarkText
                ) { Icon(Icons.Default.Add, "New chat") }
            } else if (selectedTab == 2) {
                FloatingActionButton(
                    onClick = {
                        createKind = "group"
                        showCreateCommunity = true
                    },
                    containerColor = MintGreen,
                    contentColor = DarkText
                ) { Icon(Icons.Default.Add, "Create") }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.padding(innerPadding).fillMaxSize().background(PurpleBackground)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        stringResource(id = R.string.common_search),
                        color = MintGreen.copy(alpha = 0.5f)
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        stringResource(id = R.string.common_search),
                        tint = MintGreen.copy(alpha = 0.5f)
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MintGreen,
                    unfocusedBorderColor = SurfaceGray,
                    focusedTextColor = MintGreen,
                    unfocusedTextColor = MintGreen,
                    cursorColor = MintGreen
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )

            when (selectedTab) {
                0 -> ChatsListScreen(
                    searchQuery = searchQuery,
                    onChatClick = onChatClick,
                    onCommunityClick = onCommunityClick,
                    onCommunityOpenChat = onCommunityOpenChat
                )
                1 -> UpdatesScreen(
                    searchQuery = searchQuery,
                    onContactClick = { name -> onChatClick(name, name) },
                    onCommunityClick = onCommunityClick
                )
                2 -> CommunitiesScreen(
                    searchQuery = searchQuery,
                    onCommunityClick = onCommunityClick
                )
                3 -> CallsScreen(
                    searchQuery = searchQuery,
                    onCallClick = onCallClick
                )
            }
        }
    }
}