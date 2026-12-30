package dev.wafiul.kasa.ui.onboarding

import dev.wafiul.kasa.data.repository.FakeCategoryRepository
import dev.wafiul.kasa.data.repository.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshPermissions_reads_settings_and_complete_seeds_defaults() = runTest {
        val settings = FakeSettingsRepository(supportedPackages = setOf("com.bca")).apply {
            listenerEnabled = true
            notificationGranted = true
        }
        val categories = FakeCategoryRepository()
        val viewModel = OnboardingViewModel(settings, categories)

        viewModel.refreshPermissions()
        assertTrue(viewModel.listenerEnabled.value)
        assertTrue(viewModel.notificationGranted.value)
        assertEquals(setOf("com.bca"), viewModel.supportedPackages)

        viewModel.complete()
        assertEquals(1, categories.seedCalls)
        assertTrue(settings.onboardingCompleted.value)
    }
}
