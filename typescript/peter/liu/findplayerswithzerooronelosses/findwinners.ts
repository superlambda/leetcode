function findWinners(matches: number[][]): number[][] {
    
    const winnerSet = new Set<number>();
    const loserMap = new Map<number, number>();
    
    for(const match of matches) {
        winnerSet.add(match[0]);
        loserMap.set(match[1], (loserMap.get(match[1]) ?? 0) + 1);
    }
    
    const winnerList: number[] = [...winnerSet]
        .filter(winner => !loserMap.has(winner))
        .sort((a, b) => a - b);
    
    console.log([...loserMap]);
    console.log([...loserMap].map(([k, v]) => ({ k, v, type: typeof v, hit: v === 1 })));

    const loserList: number[] = [...loserMap]
        .filter(([, losses]) => losses === 1)
        .map(([key]) => key)
        .sort((a, b) => a - b);
    
    const result: number[][] = [winnerList, loserList];
    return result;
    
};

const matches: number[][] = [[1,3],[2,3],[3,6],[5,6],[5,7],[4,5],[4,8],[4,9],[10,4],[10,9]];
findWinners(matches);