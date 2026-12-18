package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AgentPhase
import com.example.model.ChatMessage
import com.example.model.MessageRole
import com.example.model.RedditPost
import com.example.model.ResearchSession
import com.example.model.SavedReport
import com.example.ui.components.AgentActivityBanner
import com.example.ui.components.CitedThreadsStrip
import com.example.ui.components.FollowUpSuggestionsBlock
import com.example.ui.components.ResearchHeroEmptyState
import com.example.ui.components.RichMarkdownText
import com.example.ui.components.SourcesListContent
import com.example.ui.components.ThreadInspectorBottomSheet
import com.example.ui.components.ToolStepRow
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResearchScreen(
    viewModel: ResearchViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    var showSourcesSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusSnackbar) {
        val msg = uiState.statusSnackbar
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = showSourcesSheet) {
        showSourcesSheet = false
    }
    BackHandler(enabled = uiState.threadInspector !is ThreadInspectorState.Closed) {
        viewModel.closeThreadInspector()
    }
    BackHandler(enabled = uiState.activeTab != MainTab.RESEARCH && uiState.activeReport == null) {
        viewModel.selectTab(MainTab.RESEARCH)
    }

    val shareSessionMarkdown: () -> Unit = {
        val md = viewModel.exportActiveSessionMarkdown()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, uiState.activeSession.title)
            putExtra(Intent.EXTRA_TEXT, md)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share_findings)))
    }

    val shareReportMarkdown: (SavedReport) -> Unit = { report ->
        val md = viewModel.exportReportMarkdown(report)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, report.title)
            putExtra(Intent.EXTRA_TEXT, md)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share_findings)))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedLayout = maxWidth >= 840.dp

        if (isExpandedLayout) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    NavigationRailItem(
                        selected = uiState.activeTab == MainTab.RESEARCH,
                        onClick = { viewModel.selectTab(MainTab.RESEARCH) },
                        icon = {
                            Icon(
                                imageVector = if (uiState.activeTab == MainTab.RESEARCH) Icons.Filled.TravelExplore else Icons.Outlined.TravelExplore,
                                contentDescription = stringResource(R.string.tab_research)
                            )
                        },
                        label = { Text(stringResource(R.string.tab_research)) },
                        modifier = Modifier.testTag("rail_tab_research")
                    )
                    NavigationRailItem(
                        selected = uiState.activeTab == MainTab.TOPICS_SUBS,
                        onClick = { viewModel.selectTab(MainTab.TOPICS_SUBS) },
                        icon = {
                            Icon(
                                imageVector = if (uiState.activeTab == MainTab.TOPICS_SUBS) Icons.Filled.Tune else Icons.Outlined.Tune,
                                contentDescription = stringResource(R.string.tab_topics_subs)
                            )
                        },
                        label = { Text(stringResource(R.string.tab_topics_subs)) },
                        modifier = Modifier.testTag("rail_tab_topics")
                    )
                    NavigationRailItem(
                        selected = uiState.activeTab == MainTab.REPORTS,
                        onClick = { viewModel.selectTab(MainTab.REPORTS) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (uiState.savedReports.isNotEmpty()) {
                                        Badge { Text(uiState.savedReports.size.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (uiState.activeTab == MainTab.REPORTS) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = stringResource(R.string.tab_reports)
                                )
                            }
                        },
                        label = { Text(stringResource(R.string.tab_reports)) },
                        modifier = Modifier.testTag("rail_tab_reports")
                    )
                }

                VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                when (uiState.activeTab) {
                    MainTab.RESEARCH -> {
                        SessionDrawerContent(
                            sessions = uiState.sessions,
                            activeSessionId = uiState.activeSession.id,
                            onNewSession = { viewModel.startNewSession() },
                            onSelectSession = { viewModel.selectSession(it) },
                            onDeleteSession = { viewModel.deleteSession(it) },
                            modifier = Modifier.width(240.dp)
                        )
                        VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                        Box(modifier = Modifier.weight(1f)) {
                            ResearchWorkspacePane(
                                uiState = uiState,
                                snackbarHostState = snackbarHostState,
                                showDrawerButton = false,
                                showSourcesButton = false,
                                onOpenDrawer = {},
                                onOpenSources = {},
                                onNewSession = { viewModel.startNewSession() },
                                onShare = shareSessionMarkdown,
                                onUpdateDraft = viewModel::updateDraftInput,
                                onSend = { viewModel.sendQuery() },
                                onStop = viewModel::stopActiveResearch,
                                onPickTopicOrFollowUp = { viewModel.sendQuery(it) },
                                onConfigureDive = { viewModel.selectTab(MainTab.TOPICS_SUBS) },
                                onSaveReport = { msg -> viewModel.saveMessageAsReport(msg) },
                                onInspectThread = viewModel::inspectThread,
                                onDismissError = viewModel::dismissError
                            )
                        }

                        VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                        Column(
                            modifier = Modifier
                                .width(300.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = stringResource(R.string.sources_pane_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(16.dp)
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            SourcesListContent(
                                subreddits = uiState.activeSession.discoveredSubreddits,
                                threads = uiState.activeSession.harvestedThreads,
                                onInspectThread = viewModel::inspectThread,
                                onAskAboutThread = { post ->
                                    viewModel.sendQuery("Read and analyze this Reddit thread in detail: ${post.fullPermalink}")
                                }
                            )
                        }
                    }

                    MainTab.TOPICS_SUBS -> {
                        Box(modifier = Modifier.weight(1f)) {
                            Scaffold(
                                containerColor = MaterialTheme.colorScheme.background,
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                topBar = {
                                    TopAppBar(
                                        title = { Text(stringResource(R.string.topics_subs_title)) },
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = MaterialTheme.colorScheme.background
                                        )
                                    )
                                }
                            ) { inner ->
                                TopicsSubredditsScreen(
                                    uiState = uiState,
                                    onUpdateTopic = viewModel::updateTopic,
                                    onToggleSubreddit = viewModel::toggleSubredditSelection,
                                    onSelectAllSubreddits = viewModel::selectAllSubreddits,
                                    onClearSelectedSubreddits = viewModel::clearSelectedSubreddits,
                                    onAddSubscribedSubreddit = viewModel::addSubscribedSubreddit,
                                    onRemoveSubscribedSubreddit = viewModel::removeSubscribedSubreddit,
                                    onUpdateSubredditSearchQuery = viewModel::updateSubredditSearchQuery,
                                    onSearchSubreddits = { q -> viewModel.searchSubredditsToSubscribe(q) },
                                    onUpdateKeywordDraft = viewModel::updateKeywordDraft,
                                    onAddKeyword = { viewModel.addKeyword() },
                                    onRemoveKeyword = viewModel::removeKeyword,
                                    onSelectDepth = viewModel::selectDiveDepth,
                                    onToggleRelatedDiscovery = viewModel::setIncludeRelatedSubreddits,
                                    onLaunchDeepDive = { viewModel.launchTargetedDeepDive() },
                                    modifier = Modifier.padding(inner)
                                )
                            }
                        }
                    }

                    MainTab.REPORTS -> {
                        Box(modifier = Modifier.weight(1f)) {
                            Scaffold(
                                containerColor = MaterialTheme.colorScheme.background,
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                topBar = {
                                    TopAppBar(
                                        title = { Text(stringResource(R.string.reports_title)) },
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = MaterialTheme.colorScheme.background
                                        )
                                    )
                                }
                            ) { inner ->
                                SavedReportsScreen(
                                    reports = uiState.savedReports,
                                    activeReport = uiState.activeReport,
                                    searchQuery = uiState.reportSearchQuery,
                                    onSearchQueryChange = viewModel::updateReportSearchQuery,
                                    onOpenReport = viewModel::openReport,
                                    onCloseReport = viewModel::closeReport,
                                    onDeleteReport = viewModel::deleteReport,
                                    onShareReport = shareReportMarkdown,
                                    onInspectThread = viewModel::inspectThread,
                                    modifier = Modifier.padding(inner)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        SessionDrawerContent(
                            sessions = uiState.sessions,
                            activeSessionId = uiState.activeSession.id,
                            onNewSession = {
                                viewModel.startNewSession()
                                viewModel.selectTab(MainTab.RESEARCH)
                                scope.launch { drawerState.close() }
                            },
                            onSelectSession = { session ->
                                viewModel.selectSession(session)
                                scope.launch { drawerState.close() }
                            },
                            onDeleteSession = { viewModel.deleteSession(it) },
                            modifier = Modifier.fillMaxHeight()
                        )
                    }
                }
            ) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            NavigationBarItem(
                                selected = uiState.activeTab == MainTab.RESEARCH,
                                onClick = { viewModel.selectTab(MainTab.RESEARCH) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.activeTab == MainTab.RESEARCH) Icons.Filled.TravelExplore else Icons.Outlined.TravelExplore,
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(R.string.tab_research)) },
                                modifier = Modifier.testTag("nav_tab_research")
                            )
                            NavigationBarItem(
                                selected = uiState.activeTab == MainTab.TOPICS_SUBS,
                                onClick = { viewModel.selectTab(MainTab.TOPICS_SUBS) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.activeTab == MainTab.TOPICS_SUBS) Icons.Filled.Tune else Icons.Outlined.Tune,
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(R.string.tab_topics_subs)) },
                                modifier = Modifier.testTag("nav_tab_topics")
                            )
                            NavigationBarItem(
                                selected = uiState.activeTab == MainTab.REPORTS,
                                onClick = { viewModel.selectTab(MainTab.REPORTS) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (uiState.savedReports.isNotEmpty()) {
                                                Badge { Text(uiState.savedReports.size.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.activeTab == MainTab.REPORTS) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                            contentDescription = null
                                        )
                                    }
                                },
                                label = { Text(stringResource(R.string.tab_reports)) },
                                modifier = Modifier.testTag("nav_tab_reports")
                            )
                        }
                    }
                ) { outerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(outerPadding)
                    ) {
                        when (uiState.activeTab) {
                            MainTab.RESEARCH -> {
                                ResearchWorkspacePane(
                                    uiState = uiState,
                                    snackbarHostState = null,
                                    showDrawerButton = true,
                                    showSourcesButton = true,
                                    onOpenDrawer = { scope.launch { drawerState.open() } },
                                    onOpenSources = { showSourcesSheet = true },
                                    onNewSession = { viewModel.startNewSession() },
                                    onShare = shareSessionMarkdown,
                                    onUpdateDraft = viewModel::updateDraftInput,
                                    onSend = { viewModel.sendQuery() },
                                    onStop = viewModel::stopActiveResearch,
                                    onPickTopicOrFollowUp = { viewModel.sendQuery(it) },
                                    onConfigureDive = { viewModel.selectTab(MainTab.TOPICS_SUBS) },
                                    onSaveReport = { msg -> viewModel.saveMessageAsReport(msg) },
                                    onInspectThread = viewModel::inspectThread,
                                    onDismissError = viewModel::dismissError,
                                    useBottomImePadding = true
                                )
                            }

                            MainTab.TOPICS_SUBS -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    TopAppBar(
                                        title = { Text(stringResource(R.string.topics_subs_title)) },
                                        navigationIcon = {
                                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                                Icon(
                                                    imageVector = Icons.Default.Menu,
                                                    contentDescription = stringResource(R.string.cd_open_sessions),
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        },
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = MaterialTheme.colorScheme.background
                                        )
                                    )
                                    TopicsSubredditsScreen(
                                        uiState = uiState,
                                        onUpdateTopic = viewModel::updateTopic,
                                        onToggleSubreddit = viewModel::toggleSubredditSelection,
                                        onSelectAllSubreddits = viewModel::selectAllSubreddits,
                                        onClearSelectedSubreddits = viewModel::clearSelectedSubreddits,
                                        onAddSubscribedSubreddit = viewModel::addSubscribedSubreddit,
                                        onRemoveSubscribedSubreddit = viewModel::removeSubscribedSubreddit,
                                        onUpdateSubredditSearchQuery = viewModel::updateSubredditSearchQuery,
                                        onSearchSubreddits = { q -> viewModel.searchSubredditsToSubscribe(q) },
                                        onUpdateKeywordDraft = viewModel::updateKeywordDraft,
                                        onAddKeyword = { viewModel.addKeyword() },
                                        onRemoveKeyword = viewModel::removeKeyword,
                                        onSelectDepth = viewModel::selectDiveDepth,
                                        onToggleRelatedDiscovery = viewModel::setIncludeRelatedSubreddits,
                                        onLaunchDeepDive = { viewModel.launchTargetedDeepDive() },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            MainTab.REPORTS -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    TopAppBar(
                                        title = { Text(stringResource(R.string.reports_title)) },
                                        navigationIcon = {
                                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                                Icon(
                                                    imageVector = Icons.Default.Menu,
                                                    contentDescription = stringResource(R.string.cd_open_sessions),
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        },
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = MaterialTheme.colorScheme.background
                                        )
                                    )
                                    SavedReportsScreen(
                                        reports = uiState.savedReports,
                                        activeReport = uiState.activeReport,
                                        searchQuery = uiState.reportSearchQuery,
                                        onSearchQueryChange = viewModel::updateReportSearchQuery,
                                        onOpenReport = viewModel::openReport,
                                        onCloseReport = viewModel::closeReport,
                                        onDeleteReport = viewModel::deleteReport,
                                        onShareReport = shareReportMarkdown,
                                        onInspectThread = viewModel::inspectThread,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showSourcesSheet && !isExpandedLayout) {
            val sourcesSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showSourcesSheet = false },
                sheetState = sourcesSheetState,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(520.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sources_pane_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    SourcesListContent(
                        subreddits = uiState.activeSession.discoveredSubreddits,
                        threads = uiState.activeSession.harvestedThreads,
                        onInspectThread = { post ->
                            showSourcesSheet = false
                            viewModel.inspectThread(post)
                        },
                        onAskAboutThread = { post ->
                            showSourcesSheet = false
                            viewModel.sendQuery("Read and analyze this Reddit thread in detail: ${post.fullPermalink}")
                        }
                    )
                }
            }
        }

        ThreadInspectorBottomSheet(
            state = uiState.threadInspector,
            onDismiss = viewModel::closeThreadInspector,
            onDeepDiveThread = { post ->
                viewModel.selectTab(MainTab.RESEARCH)
                viewModel.sendQuery("Deep dive into this specific thread and summarize key arguments: ${post.fullPermalink}")
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResearchWorkspacePane(
    uiState: ResearchUiState,
    snackbarHostState: SnackbarHostState?,
    showDrawerButton: Boolean,
    showSourcesButton: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenSources: () -> Unit,
    onNewSession: () -> Unit,
    onShare: () -> Unit,
    onUpdateDraft: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onPickTopicOrFollowUp: (String) -> Unit,
    onConfigureDive: () -> Unit,
    onSaveReport: (ChatMessage) -> Unit,
    onInspectThread: (RedditPost) -> Unit,
    onDismissError: () -> Unit,
    useBottomImePadding: Boolean = false
) {
    val listState = rememberLazyListState()
    val messages = uiState.activeSession.messages
    val streamingText = (uiState.agentPhase as? AgentPhase.Streaming)?.partialMarkdown
    val savedMessageIds = remember(uiState.savedReports) {
        uiState.savedReports.mapNotNull { it.sourceMessageId }.toSet()
    }

    LaunchedEffect(messages.size, uiState.agentPhase) {
        val totalItems = messages.size + (if (uiState.agentPhase !is AgentPhase.Idle) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            if (snackbarHostState != null) {
                SnackbarHost(snackbarHostState)
            }
        },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (showDrawerButton) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier.testTag("open_sessions_drawer_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = stringResource(R.string.cd_open_sessions),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = uiState.activeSession.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val threadCount = uiState.activeSession.harvestedThreads.size
                        val subCount = uiState.activeSession.discoveredSubreddits.size
                        if (threadCount > 0 || subCount > 0) {
                            Text(
                                text = "$subCount subreddits · $threadCount threads read",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (showSourcesButton) {
                        val sourceCount = uiState.activeSession.harvestedThreads.size
                        IconButton(
                            onClick = onOpenSources,
                            modifier = Modifier.testTag("open_sources_btn")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (sourceCount > 0) {
                                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                            Text(sourceCount.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Forum,
                                    contentDescription = stringResource(R.string.cd_view_sources),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.testTag("share_findings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(R.string.cd_share_report),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onNewSession,
                        modifier = Modifier.testTag("new_session_top_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.cd_new_research),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            )
        },
        bottomBar = {
            ResearchComposerBar(
                draft = uiState.draftInput,
                isBusy = uiState.isBusy,
                applyImePadding = useBottomImePadding,
                onDraftChange = onUpdateDraft,
                onSend = onSend,
                onStop = onStop
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
            ) {
                AnimatedVisibility(visible = uiState.errorBanner != null) {
                    uiState.errorBanner?.let { err ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onDismissError) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }

                if (messages.isEmpty() && uiState.agentPhase is AgentPhase.Idle) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item {
                            ResearchHeroEmptyState(
                                onPickStarter = { topic -> onPickTopicOrFollowUp(topic) },
                                onConfigureDive = onConfigureDive
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        itemsIndexed(messages, key = { _, msg -> msg.id }) { index, msg ->
                            val isLastAssistant = index == messages.lastIndex && msg.role == MessageRole.ASSISTANT
                            ChatMessageBubble(
                                message = msg,
                                isSavedReport = msg.id in savedMessageIds,
                                showFollowUps = isLastAssistant && !uiState.isBusy,
                                onSaveReport = { onSaveReport(msg) },
                                onSelectFollowUp = onPickTopicOrFollowUp,
                                onInspectThread = onInspectThread
                            )
                        }

                        if (uiState.agentPhase !is AgentPhase.Idle) {
                            item(key = "active_agent_phase") {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    AgentActivityBanner(phase = uiState.agentPhase)
                                    if (!streamingText.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            RichMarkdownText(
                                                markdown = streamingText,
                                                modifier = Modifier.padding(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    isSavedReport: Boolean,
    showFollowUps: Boolean,
    onSaveReport: () -> Unit,
    onSelectFollowUp: (String) -> Unit,
    onInspectThread: (RedditPost) -> Unit
) {
    if (message.role == MessageRole.USER) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 4.dp
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(max = 540.dp)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
        return
    }

    var stepsExpanded by remember(message.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (message.toolSteps.isNotEmpty()) {
            Surface(
                onClick = { stepsExpanded = !stepsExpanded },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.testTag("toggle_steps_${message.id}")
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${message.toolSteps.size} Reddit research steps",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (stepsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (stepsExpanded) "Collapse research steps" else "Expand research steps",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    AnimatedVisibility(visible = stepsExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            message.toolSteps.forEach { step ->
                                ToolStepRow(step = step)
                            }
                        }
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (message.isError) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            border = BorderStroke(
                1.dp,
                if (message.isError) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (message.isError) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                } else {
                    RichMarkdownText(markdown = message.content)
                    CitedThreadsStrip(
                        threads = message.citedThreads,
                        onInspectThread = onInspectThread
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = onSaveReport,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("save_report_btn_${message.id}")
                        ) {
                            Icon(
                                imageVector = if (isSavedReport) Icons.Default.BookmarkAdded else Icons.Default.BookmarkAdd,
                                contentDescription = null,
                                tint = if (isSavedReport) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSavedReport) "Saved to Reports" else "Save to Reports")
                        }
                    }
                }
            }
        }

        if (showFollowUps && message.followUpSuggestions.isNotEmpty()) {
            FollowUpSuggestionsBlock(
                suggestions = message.followUpSuggestions,
                enabled = true,
                onSelectSuggestion = onSelectFollowUp
            )
        }
    }
}

@Composable
private fun ResearchComposerBar(
    draft: String,
    isBusy: Boolean,
    applyImePadding: Boolean,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (applyImePadding) Modifier.imePadding() else Modifier)
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.input_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (!isBusy) onSend() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("research_topic_input")
                )

                if (isBusy) {
                    IconButton(
                        onClick = onStop,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("stop_research_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = stringResource(R.string.cd_stop_research),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onSend,
                        enabled = draft.isNotBlank(),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("send_research_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.cd_send_query),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionDrawerContent(
    sessions: List<ResearchSession>,
    activeSessionId: String,
    onNewSession: () -> Unit,
    onSelectSession: (ResearchSession) -> Unit,
    onDeleteSession: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Button(
            onClick = onNewSession,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("drawer_new_dive_btn")
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_new_deep_dive))
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.saved_sessions_header),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        if (sessions.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = stringResource(R.string.empty_sessions_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(sessions, key = { _, s -> s.id }) { _, session ->
                    val selected = session.id == activeSessionId
                    NavigationDrawerItem(
                        selected = selected,
                        onClick = { onSelectSession(session) },
                        label = {
                            Column {
                                Text(
                                    text = session.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatTimestamp(session.updatedAtMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        badge = {
                            IconButton(
                                onClick = { onDeleteSession(session.id) },
                                modifier = Modifier.testTag("delete_session_${session.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_session),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.testTag("session_item_${session.id}")
                    )
                }
            }
        }
    }
}

private fun formatTimestamp(epochMs: Long): String {
    return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(epochMs))
}
