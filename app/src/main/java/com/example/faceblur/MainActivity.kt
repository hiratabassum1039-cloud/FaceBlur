package com.example.faceblur

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.NavigationUI
import androidx.navigation.ui.setupWithNavController
import com.example.faceblur.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        val theme = com.example.faceblur.core.AppPreferences(this).theme
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(when (theme) {
            "Light" -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            "Dark" -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        })
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            insets
        }

        binding.appBar.visibility = View.GONE

        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment_content_main) as NavHostFragment
        val navController = navHostFragment.navController

        binding.bottomNavigation.setupWithNavController(navController)
        // Keep Home as the single root destination when returning from a tab.
        // NavigationUI continues to handle the other bottom-navigation items.
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            if (item.itemId == R.id.FirstFragment) {
                if (navController.currentDestination?.id != R.id.FirstFragment) {
                    val returnedToHome = navController.popBackStack(R.id.FirstFragment, false)
                    if (!returnedToHome) {
                        navController.navigate(
                            R.id.FirstFragment,
                            null,
                            NavOptions.Builder()
                                .setLaunchSingleTop(true)
                                .setPopUpTo(R.id.FirstFragment, false)
                                .build()
                        )
                    }
                }
                true
            } else {
                NavigationUI.onNavDestinationSelected(item, navController)
            }
        }
        binding.bottomNavigation.itemIconTintList = null
        binding.bottomNavigation.setItemActiveIndicatorEnabled(false)
        binding.bottomNavigation.post {
            val items = binding.bottomNavigation.getChildAt(0) as? ViewGroup
            if (items != null && items.childCount == 3) {
                val offset = 6f * resources.displayMetrics.density
                val direction = if (binding.root.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1f else 1f
                items.getChildAt(0).translationX = -offset * direction
                items.getChildAt(2).translationX = offset * direction
            }
        }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            when (destination.id) {
                R.id.FirstFragment, R.id.RecentsFragment, R.id.SettingsFragment -> {
                    binding.bottomNavigation.visibility = View.VISIBLE
                }
                else -> {
                    binding.bottomNavigation.visibility = View.GONE
                }
            }
        }
    }
}
