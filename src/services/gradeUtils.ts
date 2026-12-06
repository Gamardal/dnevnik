import { Grade, SubjectSummary } from '@/types/diary';

export function calculateWeightedAverage(grades: Grade[]): number {
  if (grades.length === 0) return 0;
  let weightedSum = 0;
  let totalWeight = 0;
  for (const grade of grades) {
    weightedSum += grade.value * grade.weight;
    totalWeight += grade.weight;
  }
  if (totalWeight === 0) return 0;
  return Number((weightedSum / totalWeight).toFixed(2));
}

export function calculateSimpleAverage(grades: Grade[]): number {
  if (grades.length === 0) return 0;
  const sum = grades.reduce((acc, g) => acc + g.value, 0);
  return Number((sum / grades.length).toFixed(2));
}

export function groupGradesBySubject(grades: Grade[]): SubjectSummary[] {
  const bySubject = new Map<string, Grade[]>();
  for (const grade of grades) {
    const existing = bySubject.get(grade.subject) ?? [];
    existing.push(grade);
    bySubject.set(grade.subject, existing);
  }

  return Array.from(bySubject.entries())
    .map(([subject, subjectGrades]) => {
      const sorted = [...subjectGrades].sort((a, b) => b.date.localeCompare(a.date));
      return {
        subject,
        weightedAverage: calculateWeightedAverage(sorted),
        simpleAverage: calculateSimpleAverage(sorted),
        gradesCount: sorted.length,
        grades: sorted,
      };
    })
    .sort((a, b) => a.subject.localeCompare(b.subject, 'ru'));
}

export function getWeightDescription(weight: number): string {
  switch (weight) {
    case 5:
      return 'Итоговая / КР';
    case 4:
      return 'Контрольная';
    case 3:
      return 'Важная работа';
    case 2:
      return 'Повышенная';
    default:
      return 'Обычная';
  }
}

/**
 * Calculates how many consecutive 5s (with weight=1) are needed to reach targetAvg.
 */
export function fivesNeededForTarget(grades: Grade[], targetAvg: number): number {
  const currentAvg = calculateWeightedAverage(grades);
  if (currentAvg >= targetAvg) return 0;

  let weightedSum = grades.reduce((acc, g) => acc + g.value * g.weight, 0);
  let totalWeight = grades.reduce((acc, g) => acc + g.weight, 0);

  let count = 0;
  while (count < 20) {
    count += 1;
    weightedSum += 5;
    totalWeight += 1;
    if (weightedSum / totalWeight >= targetAvg) {
      return count;
    }
  }
  return count;
}
