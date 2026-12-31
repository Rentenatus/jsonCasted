/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log.def;

import de.jare.log.Log;
import de.jare.log.LogTrigger;
import de.jare.log.LogTriggerType;
import de.jare.log.trigger.ClickTrigger;
import de.jare.log.trigger.CountTrigger;
import de.jare.log.trigger.EventTrigger;
import de.jare.log.trigger.LevelTrigger;
import de.jare.log.trigger.MaxClickTrigger;

/**
 * JSON-persistable trigger definition: a {@link LogTriggerType} plus the attributes the selected
 * implementation uses. {@link #toTrigger()} builds the runtime {@link LogTrigger} — once and cached
 * (correction vs. the supply original, which allocated a new trigger per log entry per def).
 *
 * <p>
 * {@code category} is a free string (logger name); {@code level} is a level name of the active
 * {@link de.jare.log.LogLevelScheme} (resolved to a severity int at trigger build time).
 * </p>
 *
 * @author Janusch Rentenatus
 */
public class LogTriggerDef {

    private LogTriggerType type;
    private Long click;
    private Integer count;
    private Long maxClick;
    private String category;
    private String level;
    private String name;

    /**
     * Correction: the built trigger is cached instead of being re-allocated on every log entry.
     * Cleared when the level scheme is swapped (see {@link Log#setLevelScheme}).
     */
    private volatile LogTrigger cachedTrigger;

    public LogTriggerDef() {
    }

    public LogTriggerDef(final LogTriggerType type) {
        this.type = type;
    }

    /**
     * Builds (once) and returns the runtime trigger. Returns {@code null} when no type is set.
     */
    public LogTrigger toTrigger() {
        LogTrigger t = cachedTrigger;
        if (t == null) {
            t = buildTrigger();
            cachedTrigger = t;
        }
        return t;
    }

    /**
     * Drops the cached trigger (called when the level scheme is swapped).
     */
    public void clearCache() {
        cachedTrigger = null;
    }

    private LogTrigger buildTrigger() {
        if (type == null) {
            return null;
        }
        switch (type) {
            case CLICK:
                return new ClickTrigger(click != null ? click : -1L);
            case LEVEL: {
                int min = Log.DEFAULT_MIN_SEVERITY; // default like classic INFO
                if (level != null) {
                    final int v = Log.get().getLevelScheme().valueByName(level);
                    if (v != Integer.MIN_VALUE) {
                        min = v;
                    }
                }
                return new LevelTrigger(category, min);
            }
            case EVENT:
                return new EventTrigger(name);
            case COUNT:
                return new CountTrigger(count != null ? count : 0);
            case MAX_CLICK:
                return new MaxClickTrigger(maxClick != null ? maxClick : Long.MAX_VALUE);
            default:
                return null;
        }
    }

    public LogTriggerType getType() {
        return type;
    }

    public void setType(final LogTriggerType type) {
        this.type = type;
    }

    public Long getClick() {
        return click;
    }

    public void setClick(final Long click) {
        this.click = click;
    }

    public Integer getCount() {
        return count;
    }

    public void setCount(final Integer count) {
        this.count = count;
    }

    public Long getMaxClick() {
        return maxClick;
    }

    public void setMaxClick(final Long maxClick) {
        this.maxClick = maxClick;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(final String category) {
        this.category = category;
    }

    public String getLevel() {
        return level;
    }

    public void setLevel(final String level) {
        this.level = level;
    }

    public String getName() {
        return name;
    }

    public void setName(final String name) {
        this.name = name;
    }

}
