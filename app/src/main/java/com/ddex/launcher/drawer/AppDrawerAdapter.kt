package com.ddex.launcher.drawer

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ddex.launcher.R
import com.ddex.launcher.data.AppInfo
import com.ddex.launcher.data.LauncherSettings

class AppDrawerAdapter(
    private val context: Context,
    private val settings: LauncherSettings,
    initialList: List<AppInfo>,
    private val onAppClick: (AppInfo, View) -> Unit,
    private val onAppLongClick: ((AppInfo, View) -> Unit)? = null,
    private val onAppDrag: ((View, AppInfo) -> Unit)? = null
) : ListAdapter<AppInfo, AppDrawerAdapter.AppViewHolder>(AppDiffCallback()) {

    init {
        submitList(initialList)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val view = LayoutInflater.from(context)
            .inflate(R.layout.item_app_drawer, parent, false)
        return AppViewHolder(view)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class AppViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.app_icon)
        private val labelView: TextView = itemView.findViewById(R.id.app_label)

        fun bind(appInfo: AppInfo) {
            val override = settings.getOverrideFor(appInfo.componentName.flattenToString())
            iconView.setImageDrawable(
                appInfo.icon ?: ContextCompat.getDrawable(context, android.R.drawable.sym_def_app_icon)
            )
            labelView.text = override?.customLabel ?: appInfo.displayLabel
            labelView.visibility = if (settings.showLabels) View.VISIBLE else View.GONE
            labelView.maxLines = 1
            labelView.ellipsize = android.text.TextUtils.TruncateAt.END

            val iconSize = (settings.iconSizeDp * context.resources.displayMetrics.density).toInt()
            val iconParams = iconView.layoutParams
            if (iconParams != null) {
                iconParams.width = iconSize
                iconParams.height = iconSize
                iconView.layoutParams = iconParams
            }

            labelView.textSize = settings.labelSizeSp.toFloat()
            itemView.setOnClickListener { onAppClick(appInfo, itemView) }
            if (onAppDrag != null) {
                itemView.setOnLongClickListener(null)
                onAppDrag.invoke(itemView, appInfo)
            } else {
                itemView.setOnLongClickListener {
                    onAppLongClick?.invoke(appInfo, itemView)
                    true
                }
            }
        }
    }

    class AppDiffCallback : DiffUtil.ItemCallback<AppInfo>() {
        override fun areItemsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            return oldItem.componentName == newItem.componentName
        }

        override fun areContentsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            return oldItem == newItem
        }
    }
}
