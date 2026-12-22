package com.startup.social.driver;

import com.startup.social.entity.DriverProfile;

/** Kim puan toplar ve yolcu başına kaç: şirketin sürücüsü toplamaz, bireysel sürücü toplar. */
final class RewardProgram {

    private static final int DEFAULT_POINTS_PER_PASSENGER = 10;
    private static final int MAX_POINTS_PER_PASSENGER = 100;

    private RewardProgram() {
    }

    static void configure(DriverProfile driverProfile, Integer requestedPointsPerPassenger) {
        boolean rewardProgramEnabled = !driverProfile.isCompanyOnly() && !driverProfile.isManagedByCompany();
        driverProfile.setRewardProgramEnabled(rewardProgramEnabled);
        driverProfile.setRewardPointsPerPassenger(rewardProgramEnabled
                ? normalizePointsPerPassenger(requestedPointsPerPassenger)
                : 0);
    }

    private static int normalizePointsPerPassenger(Integer requestedPointsPerPassenger) {
        if (requestedPointsPerPassenger == null || requestedPointsPerPassenger <= 0) {
            return DEFAULT_POINTS_PER_PASSENGER;
        }
        return Math.min(requestedPointsPerPassenger, MAX_POINTS_PER_PASSENGER);
    }
}
