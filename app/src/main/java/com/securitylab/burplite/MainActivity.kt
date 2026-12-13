package com.securitylab.burplite

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.securitylab.burplite.ui.BrowserFragment
import com.securitylab.burplite.ui.DecoderFragment
import com.securitylab.burplite.ui.HistoryFragment
import com.securitylab.burplite.ui.IntruderFragment
import com.securitylab.burplite.ui.ProxyFragment
import com.securitylab.burplite.ui.RepeaterFragment
import com.securitylab.burplite.ui.ScannerFragment

class MainActivity : AppCompatActivity() {

    private val tabTitles = listOf("Proxy", "Browser", "History", "Repeater", "Intruder", "Scanner", "Decoder")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        setSupportActionBar(findViewById(R.id.toolbar))

        val viewPager = findViewById<ViewPager2>(R.id.viewPager)
        val tabLayout = findViewById<TabLayout>(R.id.tabLayout)
        viewPager.offscreenPageLimit = 1

        viewPager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount(): Int = tabTitles.size
            override fun createFragment(position: Int): Fragment = when (position) {
                0 -> ProxyFragment()
                1 -> BrowserFragment()
                2 -> HistoryFragment()
                3 -> RepeaterFragment()
                4 -> IntruderFragment()
                5 -> ScannerFragment()
                else -> DecoderFragment()
            }
        }

        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
            tab.text = tabTitles[position]
        }.attach()
    }
}
