import { type LatLng } from '../../lib/geo';
import { t } from '../../lib/i18n';
import type { DriverCommuteLocationPayload, ProfileResponse } from '../../types/api';

export type DriverCommuteTarget = 'home' | 'work';

export type DriverCommuteDirection = 'toWork' | 'toHome';

export type DriverCommuteLocation = LatLng & {
  address: string;
  placeId?: string;
};

export const defaultCommutePickerCenter = { latitude: 38.4612, longitude: 27.1618 };

/** Yolcu profilinden ev/iş kısayolu konumu (sürücü commute'unun ProfileResponse karşılığı). */
export function passengerCommuteLocation(profile: ProfileResponse | undefined | null, target: DriverCommuteTarget): DriverCommuteLocation | null {
  if (!profile) {
    return null;
  }

  const address = target === 'home' ? profile.homeAddress : profile.workAddress;
  const placeId = target === 'home' ? profile.homePlaceId : profile.workPlaceId;
  const snappedLatitude = target === 'home' ? profile.homeSnappedLatitude : profile.workSnappedLatitude;
  const snappedLongitude = target === 'home' ? profile.homeSnappedLongitude : profile.workSnappedLongitude;
  const latitude = snappedLatitude ?? (target === 'home' ? profile.homeLatitude : profile.workLatitude);
  const longitude = snappedLongitude ?? (target === 'home' ? profile.homeLongitude : profile.workLongitude);

  // == null → hem undefined hem JSON null'ı yakalar (backend ayarsız alanı null döndürür)
  if (latitude == null || longitude == null) {
    return null;
  }

  return {
    latitude,
    longitude,
    address: address ?? (target === 'home' ? t('Ev') : t('İş')),
    placeId,
  };
}

/**
 * Konum seçicide gösterilecek nokta: kullanıcının KENDİ seçtiği ham koordinat.
 * (Eskiden yola oturtulmuş nokta gösteriliyordu → seçici her açılışta pini biraz kaydırıyor,
 * "Kaydet"e basınca kayık nokta tekrar kaydedilip her seferinde biraz daha kayıyordu.)
 */
export function commutePickerLocation(profile: ProfileResponse | undefined | null, target: DriverCommuteTarget): DriverCommuteLocation | null {
  if (!profile) return null;
  const latitude = target === 'home' ? profile.homeLatitude : profile.workLatitude;
  const longitude = target === 'home' ? profile.homeLongitude : profile.workLongitude;
  if (latitude == null || longitude == null) return null;
  return {
    latitude,
    longitude,
    address: (target === 'home' ? profile.homeAddress : profile.workAddress) ?? (target === 'home' ? t('Ev') : t('İş')),
    placeId: (target === 'home' ? profile.homePlaceId : profile.workPlaceId) ?? undefined,
  };
}

/** What the server saves when one of the two places changes. The other place stays as it is. */
export function commutePayload(target: DriverCommuteTarget, location: DriverCommuteLocation): DriverCommuteLocationPayload {
  return target === 'home'
    ? { homeAddress: location.address, homePlaceId: location.placeId, homeLatitude: location.latitude, homeLongitude: location.longitude }
    : { workAddress: location.address, workPlaceId: location.placeId, workLatitude: location.latitude, workLongitude: location.longitude };
}
