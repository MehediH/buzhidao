package dev.mehedi.buzhidao.system

import android.app.admin.DeviceAdminReceiver

/**
 * Device Owner receiver enabling Android Dedicated Device (Lock Task) mode
 * so Buzhidao runs with zero Android status bar, bottom navigation bar, or swipe-up gestures.
 */
class BuzhidaoDeviceAdminReceiver : DeviceAdminReceiver()
