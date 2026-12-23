import { useQuery } from '@tanstack/react-query';
import { api } from '../../lib/api';
import { useFeature } from '../../lib/features';

type RatingSummary = { userId: number; average: number | null; count: number };

export function useMyRating(userId?: number) {
  const enabled = useFeature('trip-rating');
  return useQuery({
    queryKey: ['rating', userId],
    queryFn: async () => (await api.get<RatingSummary>(`/api/ratings/users/${userId}`)).data,
    enabled: enabled && userId != null,
  });
}
