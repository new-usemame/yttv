package com.liskovsoft.smartyoutubetv2.tv.ui.modern.widgets;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.bitmap.CircleCrop;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.BrowseSection;
import com.liskovsoft.smartyoutubetv2.common.utils.ImageRefresh;
import com.liskovsoft.smartyoutubetv2.common.utils.NetworkReturn;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.modern.browse.RailModel;
import com.liskovsoft.smartyoutubetv2.tv.ui.modern.common.ModernColorScheme;
import com.liskovsoft.smartyoutubetv2.tv.ui.modern.common.ModernIcons;
import com.liskovsoft.smartyoutubetv2.tv.ui.modern.common.ModernRtl;
import com.liskovsoft.smartyoutubetv2.tv.ui.modern.common.ModernText;
import com.liskovsoft.smartyoutubetv2.tv.ui.modern.common.ModernTheme;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Navigation rail at the start of the screen (the right in a right-to-left language). Collapsed it shows icons only, focused
 * it expands and shows labels.<br/>
 * The rail has a fixed size: expanding only animates alpha and translations (no relayout per frame).<br/>
 * While collapsed it can't take focus by itself, the host enters it with {@link #focusSelected()}.
 */
public class ModernNavRail extends FrameLayout {
    private static final int SECTION_FOCUS_DELAY_MS = 300;
    private static final int TYPE_ACCOUNT = 0;
    private static final int TYPE_SECTION = 2;
    private static final int TYPE_EDIT = 9;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final List<View> mItems = new ArrayList<>();
    private final View mBackground;
    /**
     * Of a gradient color scheme, null for the others
     */
    private final View mEdge;
    private final LinearLayout mList;
    private final ScrollView mScroll;
    private final View mAccountItem;
    private final int mListShiftCollapsed;
    private final int mCollapsedWidth;
    private final int mPrimaryColor;
    private final int mInactiveColor;
    private final int mOnLightColor;
    private Listener mListener;
    private RailModel mModel;
    private int mSelectedId = -1;
    private boolean mIsExpanded;
    private String mAvatarUrl;
    // The avatar is shown (untinted), not the account icon in its place
    private boolean mIsAvatarShown;
    private boolean mIsAvatarFailed;
    private float mExpandFraction;
    private ValueAnimator mAnimator;
    private Runnable mPendingFocus;
    // EDIT was pressed: the hidden sections are listed too, OK picks an item up, the end key hides or shows it
    private boolean mIsEditMode;
    // The item picked up, by OK in the edit mode or by holding OK on it: up and down move it, OK puts it down
    @Nullable
    private View mMoving;
    private boolean mIsOrderChanged;
    private final Set<Integer> mHidden = new HashSet<>();
    private final Set<Integer> mHiddenBefore = new HashSet<>();
    // Set while edited: shown when it's done
    private boolean mIsModelPending;
    @Nullable
    private View mEditItem;
    @Nullable
    private TextView mHint;
    private final ViewTreeObserver.OnGlobalFocusChangeListener mFocusListener = (oldFocus, newFocus) -> onFocusMoved(newFocus);
    private final NetworkReturn.Listener mNetworkListener = this::onNetworkReturned;

    public interface Listener {
        void onSectionFocused(int sectionId);
        void onSectionClicked(int sectionId);
        /**
         * The menu key: what can be done with the section
         */
        void onSectionMenu(int sectionId);
        /**
         * Ids to names
         */
        Map<Integer, String> getHiddenSections();
        /**
         * @param sectionIds the ones shown, in their order
         * @param isOnlyMoved none was hidden or shown
         */
        void onSectionsEdited(List<Integer> sectionIds, boolean isOnlyMoved);
        void onAccountClicked();
        void onAccountLongClicked();
        void onExpandChanged(float fraction);
    }

    private static final class Entry {
        final int type;
        final int id;

        Entry(int type, int id) {
            this.type = type;
            this.id = id;
        }
    }

    public ModernNavRail(Context context) {
        super(context);

        Resources res = getResources();
        mListShiftCollapsed = res.getDimensionPixelSize(R.dimen.modern_rail_first_item_y_collapsed)
                - res.getDimensionPixelSize(R.dimen.modern_rail_first_item_y_expanded);
        mPrimaryColor = ModernColorScheme.textPrimary(context);
        mInactiveColor = ModernColorScheme.iconInactive(context);
        mOnLightColor = ModernColorScheme.onFocusedPill(context);
        int itemX = res.getDimensionPixelSize(R.dimen.modern_rail_item_x);
        int itemHeight = res.getDimensionPixelSize(R.dimen.modern_rail_item_height);
        // The strip of the icons, from the edge of the screen
        mCollapsedWidth = itemX + res.getDimensionPixelSize(R.dimen.modern_rail_item_width_collapsed);

        // Collapsed the rail is transparent so tiles next to it are never covered
        mBackground = new View(context);
        // A gradient scheme: a layer of it as Discord's server rail, lighter than the screen, the gradient staying still and one
        // across both, with Discord's subtle edge where the rows begin. The others: their brand color.
        boolean isLayer = ModernColorScheme.setLayerBackground(mBackground, ModernColorScheme.Layer.HIGHER);

        if (!isLayer) {
            mBackground.setBackgroundColor(ModernColorScheme.brand(context));
        }

        // Only its alpha changes as the rail expands: no offscreen layer needed
        mBackground.setAlpha(0);
        addView(mBackground, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        if (isLayer) {
            mEdge = new View(context);
            mEdge.setBackgroundColor(ModernColorScheme.borderSubtle(context));
            mEdge.setAlpha(0);
            addView(mEdge, new LayoutParams(res.getDimensionPixelSize(R.dimen.modern_layer_edge), LayoutParams.MATCH_PARENT, Gravity.END));
        } else {
            mEdge = null;
        }

        mAccountItem = createItem(new Entry(TYPE_ACCOUNT, -1));

        // The avatar twice the size of the icons, on the same center (its name stays with the other labels)
        int iconSize = res.getDimensionPixelSize(R.dimen.modern_rail_icon_size);
        int avatarSize = res.getDimensionPixelSize(R.dimen.modern_rail_account_avatar_size);
        View avatar = mAccountItem.findViewById(R.id.modern_rail_icon);
        FrameLayout.LayoutParams avatarParams = (FrameLayout.LayoutParams) avatar.getLayoutParams();
        avatarParams.width = avatarSize;
        avatarParams.height = avatarSize;
        avatarParams.setMarginStart(res.getDimensionPixelSize(R.dimen.modern_rail_icon_start) - (avatarSize - iconSize) / 2);
        avatar.setLayoutParams(avatarParams);

        LayoutParams accountParams = new LayoutParams(LayoutParams.MATCH_PARENT, itemHeight);
        accountParams.leftMargin = itemX;
        accountParams.rightMargin = itemX;
        accountParams.topMargin = res.getDimensionPixelSize(R.dimen.modern_rail_account_y);
        addView(mAccountItem, accountParams);

        mScroll = new ScrollView(context);
        mScroll.setVerticalScrollBarEnabled(false);
        mScroll.setVerticalFadingEdgeEnabled(true);
        mScroll.setFadingEdgeLength(itemHeight);
        mList = new LinearLayout(context);
        mList.setOrientation(LinearLayout.VERTICAL);
        mList.setPadding(itemX, 0, itemX, 0);
        mScroll.addView(mList, new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        LayoutParams scrollParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        scrollParams.topMargin = res.getDimensionPixelSize(R.dimen.modern_rail_first_item_y_expanded);
        // One list, as the classic sidebar: Settings in its place, no separator, no Search (the top bar searches)
        scrollParams.bottomMargin = res.getDimensionPixelSize(R.dimen.modern_rail_settings_bottom);
        addView(mScroll, scrollParams);

        setLayoutParams(new ViewGroup.LayoutParams(res.getDimensionPixelSize(R.dimen.modern_rail_width_expanded), ViewGroup.LayoutParams.MATCH_PARENT));
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        applyExpand();
    }

    public void setListener(Listener listener) {
        mListener = listener;
    }

    public int getExpandShift() {
        return getResources().getDimensionPixelSize(R.dimen.modern_rail_content_shift_expanded);
    }

    /**
     * Rebuild items after sections changed.
     */
    public void setModel(RailModel model) {
        mModel = model;

        if (isEditing()) {
            mIsModelPending = true;
            return;
        }

        View focused = findFocus();
        Entry focusedEntry = focused != null ? findEntry(focused) : null;

        mList.removeAllViews();
        mItems.clear();
        mItems.add(mAccountItem);

        for (int i = 0; i < model.size(); i++) {
            addListItem(createItem(new Entry(TYPE_SECTION, model.get(i).getId())));
        }

        if (model.size() > 0) {
            mEditItem = createItem(new Entry(TYPE_EDIT, -1));
            addListItem(mEditItem);
        }

        applyExpand();
        applyState();

        if (focusedEntry != null) {
            View restored = findItem(focusedEntry.type, focusedEntry.id);
            if (restored == null) {
                // It was hidden
                restored = firstSection();
            }
            if (restored != null) {
                restored.requestFocus();
            }
        }
    }

    public void setSelectedSection(int sectionId) {
        mSelectedId = sectionId;
        applyState();
    }

    /**
     * The account item can be hidden (top buttons setting).
     */
    public void setAccountVisible(boolean visible) {
        mAccountItem.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private int firstVisibleIndex() {
        for (int i = 0; i < mItems.size(); i++) {
            if (mItems.get(i).getVisibility() == View.VISIBLE) {
                return i;
            }
        }
        return 0;
    }

    public void setAccount(String name, String avatarUrl) {
        TextView label = mAccountItem.findViewById(R.id.modern_rail_label);
        label.setText(name);
        mAvatarUrl = avatarUrl;

        if (avatarUrl == null) {
            setAvatarFailed(false);
        }

        loadAvatar(false);
    }

    /**
     * The account icon in the avatar's place while it loads, and if it fails: loaded again when the network comes back
     *
     * @param keepShown the avatar shown stays till the new one is in (it changed at its url, see ImageRefresh)
     */
    private void loadAvatar(boolean keepShown) {
        ImageView icon = mAccountItem.findViewById(R.id.modern_rail_icon);
        String url = mAvatarUrl;
        Drawable shown = keepShown && mIsAvatarShown ? ViewUtil.copyOfImage(icon) : null;
        // The avatar kept: untinted still
        mIsAvatarShown = shown != null;

        if (url == null) {
            Glide.with(getContext()).clear(icon);
            icon.setImageResource(R.drawable.modern_ic_account_circle);
        } else {
            long version = ImageRefresh.getVersion(getContext(), url);
            RequestBuilder<Drawable> request = Glide.with(getContext())
                    .load(url)
                    .signature(ImageRefresh.getSignature(version))
                    .transform(new CircleCrop());
            request = shown != null ? request.placeholder(shown) : request.placeholder(R.drawable.modern_ic_account_circle);
            request.error(R.drawable.modern_ic_account_circle)
                    .listener(new RequestListener<Drawable>() {
                        @Override
                        public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Drawable> target, boolean isFirstResource) {
                            if (url.equals(mAvatarUrl)) {
                                // The account icon in its place: tinted
                                mIsAvatarShown = false;
                                setAvatarFailed(true);
                                applyState();
                            }

                            return false;
                        }

                        @Override
                        public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target, DataSource dataSource, boolean isFirstResource) {
                            if (url.equals(mAvatarUrl)) {
                                setAvatarFailed(false);
                                // Untinted before the avatar is set, in the same frame
                                mIsAvatarShown = true;
                                applyState();
                                ImageRefresh.onShown(getContext(), model, version, dataSource, () -> {
                                    if (isAttachedToWindow() && url.equals(mAvatarUrl)) {
                                        loadAvatar(true);
                                    }
                                });
                            }

                            return false;
                        }
                    })
                    .into(icon);
        }

        applyState();
    }

    /**
     * Failed: waits for the network to come back while the rail is shown. Kept through the retries, till one loads, so a return
     * during one isn't missed.
     */
    private void setAvatarFailed(boolean failed) {
        mIsAvatarFailed = failed;

        if (failed && isAttachedToWindow()) {
            NetworkReturn.addListener(getContext(), mNetworkListener);
        } else if (!failed) {
            NetworkReturn.removeListener(mNetworkListener);
        }
    }

    private void onNetworkReturned() {
        if (mIsAvatarFailed) {
            loadAvatar(false);
        }
    }

    /**
     * Enter the rail from the content: focus the selected section.
     */
    public boolean focusSelected() {
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        View item = findItem(TYPE_SECTION, mSelectedId);

        if (item == null) {
            item = firstSection();
        }

        boolean focused = item != null && item.requestFocus();

        if (!focused) {
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        }

        return focused;
    }

    public boolean isExpanded() {
        return mIsExpanded;
    }

    /**
     * Collapsed, the rail keeps its expanded size (see {@link #applyExpand()}): past the icons it lies over the content,
     * transparent. A mouse (or a touch screen) there reaches the content, not the hidden labels and list of the rail.<br/>
     * Decided on the down event: the rest of a gesture goes where its down went.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && isOverContent(event)) {
            return false;
        }

        return super.dispatchTouchEvent(event);
    }

    /**
     * The mouse wheel past the icons scrolls the content, not the hidden list of the rail.
     */
    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_SCROLL && isOverContent(event)) {
            return false;
        }

        return super.dispatchGenericMotionEvent(event);
    }

    private boolean isOverContent(MotionEvent event) {
        if (mIsExpanded) {
            return false;
        }

        float fromStart = ModernRtl.isRtl(this) ? getWidth() - event.getX() : event.getX();

        return fromStart >= mCollapsedWidth;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnGlobalFocusChangeListener(mFocusListener);

        if (mIsAvatarFailed) {
            NetworkReturn.addListener(getContext(), mNetworkListener);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        getViewTreeObserver().removeOnGlobalFocusChangeListener(mFocusListener);
        NetworkReturn.removeListener(mNetworkListener);
        mHandler.removeCallbacksAndMessages(null);
        if (mAnimator != null) {
            mAnimator.cancel();
        }
    }

    private void addListItem(View item) {
        mList.addView(item, createItemParams());
        mItems.add(item);
    }

    private LinearLayout.LayoutParams createItemParams() {
        return new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, getResources().getDimensionPixelSize(R.dimen.modern_rail_item_height));
    }

    private View createItem(Entry entry) {
        View item = LayoutInflater.from(getContext()).inflate(R.layout.modern_rail_item, this, false);
        item.setTag(entry);
        TextView label = item.findViewById(R.id.modern_rail_label);

        switch (entry.type) {
            case TYPE_ACCOUNT:
                ((ImageView) item.findViewById(R.id.modern_rail_icon)).setImageResource(R.drawable.modern_ic_account_circle);
                item.setOnClickListener(v -> {
                    // Now, not after the focus delay: the account picker takes the focus, which would cancel it
                    showTopSection();
                    mListener.onAccountClicked();
                });
                item.setOnLongClickListener(v -> {
                    mListener.onAccountLongClicked();
                    return true;
                });
                break;
            case TYPE_EDIT:
                // No icon: small capitals in the color of what isn't chosen
                item.findViewById(R.id.modern_rail_icon).setVisibility(View.GONE);
                label.setText(R.string.rail_edit);
                label.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.modern_rail_edit_size));
                label.setLetterSpacing(0.12f);
                item.setOnClickListener(v -> {
                    if (!finishEditing()) {
                        startEditing();
                    }
                });
                break;
            default:
                BrowseSection section = mModel.get(mModel.indexOf(entry.id));
                label.setText(ModernText.sentenceCase(section.getTitle()));
                setSectionListeners(item, entry);
                break;
        }

        setKeyListener(item);

        return item;
    }

    private void setKeyListener(View item) {
        item.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) {
                return false;
            }

            if (isEditing() && onEditKey(v, keyCode, event)) {
                return true;
            }

            if (keyCode == KeyEvent.KEYCODE_MENU && ((Entry) v.getTag()).type == TYPE_SECTION && !isEditing()) {
                mListener.onSectionMenu(((Entry) v.getTag()).id);
                return true;
            }

            // Leave the rail only toward the content. The start key (the screen edge), above the first and below the last
            // item are dead ends.
            int index = mItems.indexOf(v);
            return keyCode == ModernRtl.startKey(v)
                    || (keyCode == KeyEvent.KEYCODE_DPAD_UP && index == firstVisibleIndex())
                    || (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && index == mItems.size() - 1);
        });
    }

    private void onFocusMoved(View newFocus) {
        boolean inside = newFocus != null && isDescendant(newFocus);

        if (!inside) {
            // The focus left it another way than back, e.g. a dialog
            finishEditing();
        }

        if (inside != mIsExpanded) {
            mIsExpanded = inside;
            if (!inside) {
                setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            }
            animateExpand(inside ? 1 : 0);
        }

        // Visual state follows the focus immediately, content loading is debounced
        applyState();

        if (!inside) {
            mHandler.removeCallbacks(mPendingFocus);
            return;
        }

        Entry entry = findEntry(newFocus);

        mHandler.removeCallbacks(mPendingFocus);

        // Edited, or on EDIT: the section shown stays
        if (entry == null || entry.type == TYPE_EDIT || isEditing()) {
            return;
        }

        if (entry.type == TYPE_ACCOUNT) {
            // The account entry shows the top section, not the one shown before
            mPendingFocus = this::showTopSection;
        } else if (entry.id != mSelectedId) {
            mPendingFocus = () -> {
                mSelectedId = entry.id;
                mListener.onSectionFocused(entry.id);
            };
        } else {
            return;
        }

        mHandler.postDelayed(mPendingFocus, SECTION_FOCUS_DELAY_MS);
    }

    /**
     * The section the account entry shows: the top one
     */
    private void showTopSection() {
        mHandler.removeCallbacks(mPendingFocus);

        if (mModel == null || mModel.size() == 0) {
            return;
        }

        int sectionId = mModel.get(0).getId();

        if (sectionId != mSelectedId) {
            mSelectedId = sectionId;
            mListener.onSectionFocused(sectionId);
        }
    }

    private void animateExpand(float target) {
        if (mAnimator != null) {
            mAnimator.cancel();
        }

        mAnimator = ValueAnimator.ofFloat(mExpandFraction, target);
        mAnimator.setDuration(ModernTheme.ANIM_FAST_MS);
        mAnimator.setInterpolator(ModernTheme.fastInterpolator());
        mAnimator.addUpdateListener(animation -> {
            mExpandFraction = (float) animation.getAnimatedValue();
            applyExpand();
        });
        mAnimator.start();
    }

    /**
     * Only alpha and translations: cheap enough for every frame on low end devices.
     */
    private void applyExpand() {
        float collapse = 1 - mExpandFraction;
        mBackground.setAlpha(mExpandFraction);

        if (mEdge != null) {
            mEdge.setAlpha(mExpandFraction);
        }
        mScroll.setTranslationY(mListShiftCollapsed * collapse);

        for (View item : mItems) {
            item.findViewById(R.id.modern_rail_label).setAlpha(mExpandFraction);
        }

        if (mListener != null) {
            mListener.onExpandChanged(mExpandFraction);
        }
    }

    private void applyState() {
        View focusedView = findFocus();
        Entry focusedEntry = focusedView != null ? findEntry(focusedView) : null;

        for (View item : mItems) {
            Entry entry = (Entry) item.getTag();
            boolean focused = focusedEntry == entry;
            boolean pill = focused && mIsExpanded;
            // Expanded: the focused section shows the filled icon right away
            boolean filled = entry.type == TYPE_SECTION && (mIsExpanded && focusedEntry != null ? focused : entry.id == mSelectedId);

            item.setBackgroundResource(pill ? R.drawable.modern_rail_pill : 0);

            if (entry.type == TYPE_EDIT) {
                ((TextView) item.findViewById(R.id.modern_rail_label)).setTextColor(pill ? mOnLightColor : mInactiveColor);
                continue;
            }

            boolean isHidden = mIsEditMode && mHidden.contains(entry.id) && entry.type == TYPE_SECTION;
            item.setAlpha(isHidden && !pill ? 0.45f : 1);

            int color = pill ? mOnLightColor : (mIsExpanded || filled) ? mPrimaryColor : mInactiveColor;
            ImageView icon = item.findViewById(R.id.modern_rail_icon);
            TextView label = item.findViewById(R.id.modern_rail_label);
            label.setTextColor(pill ? mOnLightColor : mPrimaryColor);

            if (entry.type == TYPE_SECTION) {
                icon.setImageResource(item == mMoving ? R.drawable.modern_ic_move
                        : isHidden ? R.drawable.modern_ic_visibility_off : ModernIcons.forSection(entry.id, filled));
            }

            boolean isAvatar = entry.type == TYPE_ACCOUNT && mIsAvatarShown;
            ImageViewCompat.setImageTintList(icon, isAvatar ? null : ColorStateList.valueOf(color));
        }
    }

    private void setSectionListeners(View item, Entry entry) {
        item.setOnClickListener(v -> {
            if (mIsEditMode) {
                pickUp(v);
            } else {
                mListener.onSectionClicked(entry.id);
            }
        });
        item.setOnLongClickListener(v -> {
            if (mMoving == null) {
                pickUp(v);
            }
            return true;
        });
    }

    public boolean isEditing() {
        return mIsEditMode || mMoving != null;
    }

    private void startEditing() {
        mHandler.removeCallbacks(mPendingFocus);
        mIsEditMode = true;
        mHidden.clear();

        for (Map.Entry<Integer, String> hidden : mListener.getHiddenSections().entrySet()) {
            View item = LayoutInflater.from(getContext()).inflate(R.layout.modern_rail_item, this, false);
            Entry entry = new Entry(TYPE_SECTION, hidden.getKey());
            item.setTag(entry);
            ((TextView) item.findViewById(R.id.modern_rail_label)).setText(ModernText.sentenceCase(hidden.getValue()));
            setSectionListeners(item, entry);
            setKeyListener(item);
            mHidden.add(entry.id);
            mList.addView(item, mList.indexOfChild(mEditItem), createItemParams());
        }

        mHiddenBefore.clear();
        mHiddenBefore.addAll(mHidden);
        updateItems();
        ((TextView) mEditItem.findViewById(R.id.modern_rail_label)).setText(R.string.rail_done);
        View first = firstSection();

        if (first != null) {
            first.requestFocus();
        }

        applyExpand();
        applyState();
        showHint();
    }

    private void pickUp(View item) {
        mHandler.removeCallbacks(mPendingFocus);
        mMoving = item;
        applyState();
        showHint();
    }

    private void putDown() {
        mMoving = null;
        applyState();

        showHint();

        if (!mIsEditMode && !finishEditing() && mIsModelPending) {
            mIsModelPending = false;
            setModel(mModel);
        }
    }

    /**
     * Keeps what was changed
     *
     * @return false when nothing was edited
     */
    public boolean finishEditing() {
        if (!isEditing() && !mIsOrderChanged) {
            return false;
        }

        mIsEditMode = false;
        mMoving = null;
        List<Integer> shown = new ArrayList<>();
        List<View> gone = new ArrayList<>();

        for (View item : mItems) {
            Entry entry = (Entry) item.getTag();

            if (entry.type == TYPE_SECTION) {
                if (mHidden.contains(entry.id)) {
                    gone.add(item);
                } else {
                    shown.add(entry.id);
                }
            }
        }

        // The items are in their places already: made again, the focus would leave the rail with them
        if (gone.contains(findFocus())) {
            for (View item : mItems) {
                if (((Entry) item.getTag()).type == TYPE_SECTION && !gone.contains(item)) {
                    item.requestFocus();
                    break;
                }
            }
        }

        for (View item : gone) {
            mList.removeView(item);
        }

        updateItems();

        if (mEditItem != null) {
            ((TextView) mEditItem.findViewById(R.id.modern_rail_label)).setText(R.string.rail_edit);
        }

        boolean isOnlyMoved = mHidden.equals(mHiddenBefore);
        boolean isChanged = mIsOrderChanged || !isOnlyMoved;
        mHidden.clear();
        mHiddenBefore.clear();
        mIsOrderChanged = false;
        showHint();

        if (isChanged) {
            mListener.onSectionsEdited(shown, isOnlyMoved && !mIsModelPending);
        }

        if (mIsModelPending) {
            mIsModelPending = false;
            setModel(mModel);
        }

        applyState();

        return true;
    }

    /**
     * Up and down move the item picked up. In the edit mode the end key hides or shows one.
     */
    private boolean onEditKey(View item, int keyCode, KeyEvent event) {
        Entry entry = (Entry) item.getTag();
        boolean isOk = keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER;

        if (mMoving != null) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                move(-1);
            } else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                move(1);
            } else if (isOk && event.getRepeatCount() == 0) {
                // Not the repeats of the press that picked it up
                putDown();
            } else if (keyCode == KeyEvent.KEYCODE_BACK) {
                return false;
            }

            return true;
        }

        if (keyCode == ModernRtl.endKey(item) || keyCode == ModernRtl.startKey(item)) {
            // Settings stays: it's the way back to everything
            if (keyCode == ModernRtl.endKey(item) && event.getRepeatCount() == 0 && entry.type == TYPE_SECTION
                    && entry.id != MediaGroup.TYPE_SETTINGS) {
                if (!mHidden.remove(entry.id)) {
                    mHidden.add(entry.id);
                }
                applyState();
            }

            return true;
        }

        return false;
    }

    /**
     * The neighbor goes to the other side of it, so it keeps the focus
     */
    private void move(int shift) {
        int index = mList.indexOfChild(mMoving);
        View neighbor = mList.getChildAt(index + shift);

        if (neighbor == null || ((Entry) neighbor.getTag()).type != TYPE_SECTION) {
            return;
        }

        int height = mMoving.getHeight();
        mList.removeView(neighbor);
        mList.addView(neighbor, index, createItemParams());
        mIsOrderChanged = true;
        updateItems();
        slide(mMoving, -shift * height);
        slide(neighbor, shift * height);
        View moving = mMoving;
        moving.post(() -> moving.requestRectangleOnScreen(new Rect(0, -height, moving.getWidth(), 2 * height), false));
    }

    private void slide(View item, int from) {
        item.animate().cancel();
        item.setTranslationY(from);
        item.animate().translationY(0).setDuration(ModernTheme.ANIM_FAST_MS).setInterpolator(ModernTheme.fastInterpolator()).start();
    }

    private void updateItems() {
        mItems.clear();
        mItems.add(mAccountItem);

        for (int i = 0; i < mList.getChildCount(); i++) {
            mItems.add(mList.getChildAt(i));
        }
    }

    private void showHint() {
        if (mHint == null) {
            Resources res = getResources();
            mHint = new TextView(getContext());
            mHint.setTextColor(mInactiveColor);
            mHint.setTextSize(TypedValue.COMPLEX_UNIT_PX, res.getDimension(R.dimen.modern_rail_edit_size));
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            params.setMarginStart(res.getDimensionPixelSize(R.dimen.modern_rail_item_x) + res.getDimensionPixelSize(R.dimen.modern_rail_icon_start));
            params.bottomMargin = res.getDimensionPixelSize(R.dimen.modern_rail_hint_bottom);
            addView(mHint, params);
        }

        mHint.setVisibility(isEditing() ? View.VISIBLE : View.GONE);
        mHint.setText(mMoving != null ? R.string.rail_move_hint : R.string.rail_edit_hint);
    }

    private boolean isDescendant(View view) {
        View current = view;

        while (current != null) {
            if (current == this) {
                return true;
            }
            current = current.getParent() instanceof View ? (View) current.getParent() : null;
        }

        return false;
    }

    private Entry findEntry(View view) {
        View current = view;

        while (current != null && current != this) {
            if (current.getTag() instanceof Entry) {
                return (Entry) current.getTag();
            }
            current = current.getParent() instanceof View ? (View) current.getParent() : null;
        }

        return null;
    }

    @Nullable
    private View firstSection() {
        for (View item : mItems) {
            if (((Entry) item.getTag()).type == TYPE_SECTION) {
                return item;
            }
        }

        return null;
    }

    private View findItem(int type, int id) {
        for (View item : mItems) {
            Entry entry = (Entry) item.getTag();
            if (entry.type == type && (type != TYPE_SECTION || entry.id == id)) {
                return item;
            }
        }

        return null;
    }
}
