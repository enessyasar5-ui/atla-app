import { CORE_EN } from './translations/core';
import { EVENTS_EN } from './translations/events';
import { TRANSPORT_VIEWS_EN } from './translations/transport-views';
import { TRANSPORT_PAGE_EN } from './translations/transport-page';
import { ADMIN_EN } from './translations/admin';

/**
 * Türkçe kaynak metin -> İngilizce karşılık sözlüğü.
 * Alanlara bölünmüş parçalar burada birleştirilir; her parça kendi dosyasında
 * tutulur (paralel düzenlemede çakışmayı önlemek için).
 */
export const EN: Record<string, string> = {
  ...CORE_EN,
  ...EVENTS_EN,
  ...TRANSPORT_VIEWS_EN,
  ...TRANSPORT_PAGE_EN,
  ...ADMIN_EN,
};
