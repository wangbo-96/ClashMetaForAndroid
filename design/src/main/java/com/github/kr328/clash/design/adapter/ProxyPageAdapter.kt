package com.github.kr328.clash.design.adapter

import android.view.View
import android.view.ViewGroup
import androidx.databinding.Observable
import androidx.recyclerview.widget.RecyclerView
import com.github.kr328.clash.core.model.Proxy
import com.github.kr328.clash.design.BR
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.component.ProxyPageFactory
import com.github.kr328.clash.design.component.ProxyViewConfig
import com.github.kr328.clash.design.component.ProxyViewState
import com.github.kr328.clash.design.model.ProxyPageState
import com.github.kr328.clash.design.model.ProxyState
import com.github.kr328.clash.design.ui.Surface
import com.github.kr328.clash.design.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ProxyPageAdapter(
    private val surface: Surface,
    private val config: ProxyViewConfig,
    private val adapters: List<ProxyAdapter>,
    private val extraBottomPadding: Int = 0,
    private val onTopScrolledChanged: ((pageIndex: Int, isTop: Boolean) -> Unit)? = null,
    private val stateChanged: (Int) -> Unit,
) : RecyclerView.Adapter<ProxyPageFactory.Holder>() {
    private val factory = ProxyPageFactory(config)
    private var parent: RecyclerView? = null

    val states = List(adapters.size) { ProxyPageState() }
    private val pageAtTopStates = BooleanArray(adapters.size) { true }

    suspend fun updateAdapter(
        position: Int,
        proxies: List<Proxy>,
        selectable: Boolean,
        parent: ProxyState,
        links: Map<String, ProxyState>
    ) {
        val targetAdapter = adapters.getOrNull(position) ?: return

        val states = withContext(Dispatchers.Default) {
            proxies.map {
                val link = if (it.isGroup) links[it.name] else null

                ProxyViewState(config, it, parent, link)
            }
        }

        withContext(Dispatchers.Main) {
            targetAdapter.apply {
                this.selectable = selectable
                this.swapDataSet(this::states, states, false)
            }

            requestRedrawVisible()
        }
    }

    fun requestRedrawVisible() {
        val container = parent ?: return
        for (index in 0 until container.childCount) {
            val child = container.getChildAt(index) ?: continue
            factory.fromRoot(child).recyclerView.invalidateChildren()
        }
    }

    /**
     * 切换单列/双列/三列布局时刷新可见页的网格测量与复用池，避免残留旧列高或旧跨度缓存。
     */
    fun requestLayoutVisible() {
        val container = parent ?: return
        for (index in 0 until container.childCount) {
            val child = container.getChildAt(index) ?: continue
            val rv = factory.fromRoot(child).recyclerView
            rv.recycledViewPool.clear()
            rv.adapter?.notifyDataSetChanged()
            rv.requestLayout()
            rv.invalidateChildren()
        }
    }

    /**
     * 查询指定策略组页当前是否位于列表顶部，供悬浮顶栏同步液态玻璃滚动遮罩态。
     */
    fun isPageAtTop(position: Int): Boolean {
        val pageRoot = parent?.layoutManager?.findViewByPosition(position)
        if (pageRoot != null) {
            val rv = factory.fromRoot(pageRoot).recyclerView
            val atTop = rv.computeVerticalScrollOffset() <= 0
            if (position in pageAtTopStates.indices) {
                pageAtTopStates[position] = atTop
            }
            return atTop
        }
        return pageAtTopStates.getOrNull(position) ?: true
    }

    /**
     * 将指定策略组页的节点列表平滑滚动回顶部。
     */
    fun scrollToTop(position: Int) {
        val pageRoot = parent?.layoutManager?.findViewByPosition(position)
            ?: parent?.firstVisibleView
            ?: return
        val recyclerView = factory.fromRoot(pageRoot).recyclerView
        if ((recyclerView.adapter?.itemCount ?: 0) > 0) {
            recyclerView.smoothScrollToPosition(0)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProxyPageFactory.Holder {
        val holder = factory.newInstance()

        val toolbarHeight = config.context.getPixels(R.dimen.toolbar_height)
        val headerExtraHeight = config.context.getPixels(R.dimen.proxy_header_extra_height)
        val pageHorizontalMargin = config.context.getPixels(R.dimen.main_padding_horizontal)
        val cardLayoutPadding = config.context.getPixels(R.dimen.proxy_layout_padding)
        val horizontalPadding = (pageHorizontalMargin - cardLayoutPadding).coerceAtLeast(0)

        // 顶部留出悬浮标题栏与液态玻璃分段胶囊栏高度，左右扣除卡片外边距精准对齐 20dp 页面边线，底部避让悬浮底栏
        bindProxyInsets(
            recyclerView = holder.recyclerView,
            horizontalPadding = horizontalPadding,
            topPadding = toolbarHeight + headerExtraHeight,
            bottomPadding = extraBottomPadding,
        )

        holder.recyclerView.addScrolledToBottomObserver { view, bottom ->
            val position = view.position
            val state = states.getOrNull(position) ?: return@addScrolledToBottomObserver

            if (state.bottom != bottom) {
                state.bottom = bottom

                stateChanged(position)
            }
        }

        holder.recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                val pos = recyclerView.position
                if (pos !in pageAtTopStates.indices) return
                val atTop = recyclerView.computeVerticalScrollOffset() <= 0
                if (pageAtTopStates[pos] != atTop) {
                    pageAtTopStates[pos] = atTop
                    onTopScrolledChanged?.invoke(pos, atTop)
                }
            }
        })

        return holder
    }

    override fun onBindViewHolder(holder: ProxyPageFactory.Holder, position: Int) {
        val adapter = adapters[position]

        states[position].bottom = false

        holder.recyclerView.apply {
            this.position = position
            this.swapAdapter(adapter, false)
            val atTop = computeVerticalScrollOffset() <= 0
            pageAtTopStates[position] = atTop
            onTopScrolledChanged?.invoke(position, atTop)
        }
    }

    override fun getItemCount(): Int {
        return adapters.size
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        this.parent = recyclerView

        recyclerView.isFocusable = false
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        this.parent = null
    }

    /**
     * 随窗口安全区变化自动更新列表四边内边距，保留左右 16dp 对齐边距且随附着/分离周期自动解绑避免泄漏。
     */
    private fun bindProxyInsets(
        recyclerView: RecyclerView,
        horizontalPadding: Int,
        topPadding: Int,
        bottomPadding: Int,
    ) {
        fun applyInsets() {
            val t = surface.insets.top + topPadding
            val b = surface.insets.bottom + bottomPadding
            recyclerView.setPaddingRelative(horizontalPadding, t, horizontalPadding, b)
        }

        val callback = object : Observable.OnPropertyChangedCallback() {
            override fun onPropertyChanged(sender: Observable?, propertyId: Int) {
                if (propertyId == BR.insets) {
                    applyInsets()
                }
            }
        }

        recyclerView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                surface.removeOnPropertyChangedCallback(callback)
                surface.addOnPropertyChangedCallback(callback)
                applyInsets()
            }

            override fun onViewDetachedFromWindow(v: View) {
                surface.removeOnPropertyChangedCallback(callback)
            }
        })

        if (recyclerView.isAttachedToWindow) {
            surface.addOnPropertyChangedCallback(callback)
        }

        applyInsets()
    }

    private var RecyclerView.position: Int
        get() {
            return tag as? Int ?: -1
        }
        set(value) {
            tag = value
        }
}
