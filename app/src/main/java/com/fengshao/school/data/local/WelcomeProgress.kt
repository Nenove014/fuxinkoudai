package com.fengshao.school.data.local

/** 引导页进度模型。 */
data class WelcomeProgress(val completed: Boolean, val step: Int) {
    companion object {
        /** 0..5 共 6 页：介绍 / 教务 / 服务 / 偏好 / 权限 / 完成，与 WelcomeStep 枚举保持一致。 */
        const val LAST_STEP = 5

        fun resolve(initialized: Boolean, completed: Boolean, step: Int, hasExistingProfile: Boolean): WelcomeProgress =
            if (initialized) WelcomeProgress(completed, step.coerceIn(0, LAST_STEP))
            else WelcomeProgress(hasExistingProfile, if (hasExistingProfile) LAST_STEP else 0)
    }
}
